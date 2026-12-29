package io.github.shreyasthorat1809.workoutlog

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

    /** Downloads are only kept until they are installed. */
    private val folder = File(context.cacheDir, "updates")

    init {
        // Versions 1.10 to 1.15 installed in a way that could stall, and may have left one half done.
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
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
        release = latest?.takeIf { it.code > installedCode() }
        if (release == null) withContext(Dispatchers.IO) { folder.deleteRecursively() }
        if (latest == null || release == null) return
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
                val file = withContext(Dispatchers.IO) { download(release) }
                visible.first { it } // Android won't open its installer over another app
                step = UpdateStep.INSTALLING
                install(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // no connection, no space, or Android refused the file
                step = UpdateStep.FAILED
            }
        }
    }

    /** Returns the finished file, straight away if it is already here from an earlier try. */
    private suspend fun download(release: Release): File {
        val job = currentCoroutineContext()
        val file = File(folder, "workout-log-${release.name}.apk")
        if (file.exists()) return file
        folder.deleteRecursively()
        folder.mkdirs()
        val unfinished = File(folder, "unfinished")
        open("$RELEASES/download/v${release.name}/workout-log.apk") { connection ->
            if (connection.responseCode != 200) throw IOException("Status ${connection.responseCode}")
            val size = connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                unfinished.outputStream().use { output ->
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
            }
            if (size > 0 && done != size) throw IOException("Download stopped early")
        }
        if (!unfinished.renameTo(file)) throw IOException("Couldn't keep the download")
        return file
    }

    /** Opens the file in Android's own installer, just as tapping a download does. It handles every question and warning itself. */
    private fun install(file: File) {
        val shared = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(shared, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** The way around if updating from inside the app doesn't work on a phone. */
    fun openPage() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$RELEASES/latest")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
}

@Composable
fun UpdateDialog(updater: Updater) {
    val release = updater.release ?: return
    if (updater.step == UpdateStep.HIDDEN) return
    Dialog(onDismissRequest = updater::later) { UpdateCard(release.name, updater.step, updater.percent, updater::start, updater::later, updater::openPage) }
}

@Composable
fun UpdateCard(version: String, step: UpdateStep, percent: Int, onUpdate: () -> Unit, onLater: () -> Unit, onPage: () -> Unit) = Card {
    val (title, text) = when (step) {
        UpdateStep.DOWNLOADING -> "Downloading $percent%" to "Keep the app open."
        UpdateStep.INSTALLING -> "Finish in Android's installer" to "Follow the steps on the screen. If you're still seeing this, the update didn't install."
        UpdateStep.FAILED -> "Update didn't finish" to "Check your connection and free space, then try again."
        else -> "Update available" to "Version $version is ready. Your workouts and sign-in stay as they are."
    }
    Text(title, Modifier.semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    Text(text, Modifier.padding(top = 6.dp, bottom = 20.dp), color = LocalPalette.current.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val quiet = when (step) { UpdateStep.DOWNLOADING -> "Cancel"; UpdateStep.INSTALLING -> "Close"; else -> "Later" }
        PillButton(quiet, Modifier.weight(1f), main = false, onClick = onLater)
        if (step != UpdateStep.DOWNLOADING) PillButton(if (step == UpdateStep.ASK) "Update" else "Try again", Modifier.weight(1f), onClick = onUpdate)
    }
    if (step == UpdateStep.INSTALLING || step == UpdateStep.FAILED) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) { LinkButton("Download in browser instead", onPage) }
    }
}
