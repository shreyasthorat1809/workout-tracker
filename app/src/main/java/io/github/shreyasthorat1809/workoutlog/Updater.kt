package io.github.shreyasthorat1809.workoutlog

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.IntentCompat
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RELEASES = "https://github.com/shreyasthorat1809/workout-tracker/releases"
private const val HOUR = 60 * 60 * 1000L

/** [code] is GitHub's build number, which goes up by itself with every release. */
data class Release(val name: String, val code: Long)

/** GitHub answers releases/latest by sending people to a page such as releases/tag/v1.8. */
fun releaseAt(page: String?): Release? =
    Regex("""/releases/tag/v(\d+\.(\d{1,9}))$""").find(page.orEmpty())?.let { Release(it.groupValues[1], it.groupValues[2].toLong()) }

/** After "Later", the same version stays quiet for a day. A newer one asks straight away. */
fun shouldAsk(release: Release, postponed: Long, postponedAt: Long, now: Long): Boolean =
    release.code != postponed || now - postponedAt !in 0 until 24 * HOUR

enum class UpdateStep { HIDDEN, ASK, DOWNLOADING, INSTALLING, FAILED }

/** Finds new versions on GitHub and hands them to Android, which only accepts ones signed with this app's own key. */
class Updater(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val installed = context.packageManager.getPackageInfo(context.packageName, 0)
    val version: String = installed.versionName.orEmpty()

    /** The newer version, if there is one. */
    var release: Release? by mutableStateOf(null)
        private set
    var step by mutableStateOf(UpdateStep.HIDDEN)
        private set
    var percent by mutableStateOf(0)
        private set

    private val visible = MutableStateFlow(false)
    private var checkedAt = 0L
    private var work: Job? = null

    init {
        scope.launch {
            results.collect { status ->
                if (step == UpdateStep.INSTALLING) {
                    step = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) UpdateStep.HIDDEN else UpdateStep.FAILED
                }
            }
        }
    }

    fun shown() {
        visible.value = true
        val now = System.currentTimeMillis()
        if (now - checkedAt !in 0 until 6 * HOUR) scope.launch { check(now) }
    }

    fun hidden() { visible.value = false }

    private suspend fun check(now: Long) {
        val latest = try {
            withContext(Dispatchers.IO) { open("$RELEASES/latest") { it.instanceFollowRedirects = false; releaseAt(it.getHeaderField("Location")) } }
        } catch (e: IOException) {
            return // offline: the next time the app is opened will do
        }
        checkedAt = now
        release = latest?.takeIf { it.code > installedCode() } ?: return
        if (step == UpdateStep.HIDDEN && shouldAsk(latest, prefs.getLong("postponed", 0), prefs.getLong("postponedAt", 0), now)) step = UpdateStep.ASK
    }

    private fun installedCode() = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else @Suppress("DEPRECATION") installed.versionCode.toLong()

    fun ask() { if (step == UpdateStep.HIDDEN && release != null) step = UpdateStep.ASK }

    fun later() {
        work?.cancel()
        step = UpdateStep.HIDDEN
        release?.let { prefs.edit().putLong("postponed", it.code).putLong("postponedAt", System.currentTimeMillis()).apply() }
    }

    fun start() {
        val release = release ?: return
        if (work?.isActive == true) return
        percent = 0
        step = UpdateStep.DOWNLOADING
        work = scope.launch {
            try {
                val session = withContext(Dispatchers.IO) { download(release) }
                visible.first { it } // Android won't show its question over another app
                step = UpdateStep.INSTALLING
                withContext(Dispatchers.IO) { install(session) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // no connection, no space, or Android refused the file
                step = UpdateStep.FAILED
            }
        }
    }

    /** Streams the new version straight into Android's installer and returns the installer's session. */
    private suspend fun download(release: Release): Int {
        val job = currentCoroutineContext()
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                open("$RELEASES/download/v${release.name}/workout-log.apk") { connection ->
                    if (connection.responseCode != 200) throw IOException("Status ${connection.responseCode}")
                    val size = connection.contentLengthLong
                    var done = 0L
                    session.openWrite("app", 0, size).use { output ->
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                job.ensureActive()
                                output.write(buffer, 0, count)
                                done += count
                                if (size > 0) percent = (done * 100 / size).toInt()
                            }
                        }
                        session.fsync(output)
                    }
                    if (size > 0 && done != size) throw IOException("Download stopped early")
                }
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
        return id
    }

    private fun install(id: Int) {
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0 // Android adds its answer to it
        val answer = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable)
        context.packageManager.packageInstaller.openSession(id).use { it.commit(answer.intentSender) }
    }

    private inline fun <T> open(address: String, use: (HttpURLConnection) -> T): T {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            return use(connection)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        val results = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    }
}

/** Hears from Android's installer. Not reachable by other apps. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } else {
            Updater.results.tryEmit(status)
        }
    }
}

@Composable
fun UpdateDialog(updater: Updater) {
    val release = updater.release ?: return
    if (updater.step == UpdateStep.HIDDEN) return
    Dialog(onDismissRequest = updater::later) { UpdateCard(release.name, updater.step, updater.percent, updater::start, updater::later) }
}

@Composable
fun UpdateCard(version: String, step: UpdateStep, percent: Int, onUpdate: () -> Unit, onLater: () -> Unit) = Card {
    val (title, text) = when (step) {
        UpdateStep.DOWNLOADING -> "Downloading $percent%" to "Keep the app open."
        UpdateStep.INSTALLING -> "Installing" to "The app closes when it's done. Open it again to carry on."
        UpdateStep.FAILED -> "Update didn't finish" to "Check your connection and free space, then try again."
        else -> "Update available" to "Version $version is ready. Your workouts and sign-in stay as they are."
    }
    Text(title, Modifier.semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    Text(text, Modifier.padding(top = 6.dp, bottom = 20.dp), color = LocalPalette.current.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val asking = step == UpdateStep.ASK || step == UpdateStep.FAILED
        val quiet = when (step) { UpdateStep.DOWNLOADING -> "Cancel"; UpdateStep.INSTALLING -> "Close"; else -> "Later" }
        PillButton(quiet, Modifier.weight(1f), main = false, onClick = onLater)
        if (asking) PillButton(if (step == UpdateStep.FAILED) "Try again" else "Update", Modifier.weight(1f), onClick = onUpdate)
    }
}
