package io.github.shreyasthorat1809.workoutlog

import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Everything the app shows about one account, plus what still has to be sent to the server. */
data class Account(
    val log: WorkoutLog = emptyMap(),
    /** Null until the setup questions are answered. */
    val settings: Settings? = null,
    val name: String = "",
    val unsentDays: Set<LocalDate> = emptySet(),
    val unsentSettings: Boolean = false,
    val unsentName: Boolean = false,
) {
    val hasUnsent get() = unsentDays.isNotEmpty() || unsentSettings || unsentName
}

/**
 * Keeps each account's data on the phone so the app works offline. A change is saved here first and
 * then sent; [sync] sends what is waiting and picks up changes made on other devices.
 *
 * Call it from one thread (the main one). Only the network calls leave that thread.
 */
class Repository(
    private val api: Supabase,
    private val folder: File,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private val sessionFile = File(folder, "session.json")
    private val _session = MutableStateFlow(read(sessionFile)?.let(::sessionFrom))
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _account = MutableStateFlow(_session.value?.let { cached(it.userId) })
    /** Null when signed out, or before a new account has loaded for the first time. */
    val account: StateFlow<Account?> = _account.asStateFlow()

    private val syncing = Mutex()
    private val refreshing = Mutex()

    fun open(session: Session) {
        write(sessionFile, session.toJson())
        _account.value = cached(session.userId)
        _session.value = session
    }

    fun saveWorkout(day: LocalDate, parts: Set<Part>) = change {
        it.copy(log = it.log.with(day, parts), unsentDays = it.unsentDays + day)
    }

    fun saveSettings(settings: Settings) = change { it.copy(settings = settings, unsentSettings = true) }

    fun saveName(name: String) = change { it.copy(name = name, unsentName = true) }

    /** Throws [IOException] when offline and [ServerException] when the server refuses. */
    suspend fun sync() = syncing.withLock {
        val user = _session.value?.userId ?: return@withLock
        send(user)
        val log = withToken { api.workouts(it) }
        val settings = withToken { api.settings(it) }
        val name = withToken { api.name(it) }
        if (_session.value?.userId != user) return@withLock
        // Anything changed here while loading is newer than what just arrived.
        val mine = _account.value ?: Account()
        keep(
            user,
            mine.copy(
                log = mine.unsentDays.fold(log) { all, day -> all.with(day, mine.log[day].orEmpty()) },
                settings = if (mine.unsentSettings) mine.settings else settings,
                name = if (mine.unsentName) mine.name else name,
            ),
        )
    }

    private suspend fun send(user: String) {
        fun current() = _account.value.takeIf { _session.value?.userId == user }
        for (day in current()?.unsentDays.orEmpty()) {
            val parts = current()?.log?.get(day).orEmpty()
            withToken { api.saveWorkout(it, day, parts) }
            // Edited again while sending? Then it stays in line for the next round.
            current()?.let { if (it.log[day].orEmpty() == parts) keep(user, it.copy(unsentDays = it.unsentDays - day)) }
        }
        current()?.takeIf { it.unsentSettings }?.settings?.let { settings ->
            withToken { api.saveSettings(it, settings) }
            current()?.let { if (it.settings == settings) keep(user, it.copy(unsentSettings = false)) }
        }
        current()?.takeIf { it.unsentName }?.name?.let { name ->
            withToken { api.saveName(it, name) }
            current()?.let { if (it.name == name) keep(user, it.copy(unsentName = false)) }
        }
    }

    /** Refuses to sign out while something is still unsent, so nothing is lost. */
    suspend fun signOut(): Boolean {
        val session = _session.value ?: return true
        if (_account.value?.hasUnsent == true) {
            try { sync() } catch (e: IOException) { return false } catch (e: ServerException) { return false }
            if (_account.value?.hasUnsent == true) return false
        }
        accountFile(session.userId).delete()
        close()
        try { api.signOut(session.accessToken) } catch (_: IOException) {} catch (_: ServerException) {}
        return true
    }

    private fun close() {
        sessionFile.delete()
        _session.value = null
        _account.value = null
    }

    private fun change(edit: (Account) -> Account) {
        val user = _session.value?.userId ?: return
        keep(user, edit(_account.value ?: return))
    }

    private fun keep(user: String, account: Account) {
        write(accountFile(user), account.toJson())
        _account.value = account
    }

    /** Runs a call with a fresh token, renewing it once if the server says it is no longer good. */
    private suspend fun <T> withToken(call: suspend (String) -> T): T {
        val token = token(null)
        return try {
            call(token)
        } catch (e: ServerException) {
            if (e.status != 401) throw e
            call(token(token))
        }
    }

    private suspend fun token(rejected: String?): String = refreshing.withLock {
        val session = _session.value ?: throw ServerException(401, "signed_out")
        if (session.accessToken != rejected && session.expiresAt - now() > 60) return@withLock session.accessToken
        val renewed = try {
            api.refresh(session.refreshToken)
        } catch (e: ServerException) {
            // The sign-in has ended. Unsent changes stay on the phone for the next time this person signs in.
            if (e.status in 400..499 && e.status != 429 && _session.value?.userId == session.userId) close()
            throw e
        }
        if (_session.value?.userId != session.userId) throw ServerException(401, "signed_out")
        write(sessionFile, renewed.toJson())
        _session.value = renewed
        renewed.accessToken
    }

    // ---- Files

    private fun accountFile(user: String) = File(folder, "account-${user.filter { it.isLetterOrDigit() || it == '-' }}.json")
    private fun cached(user: String): Account? = read(accountFile(user))?.let(::accountFrom)

    private fun read(file: File): JSONObject? =
        runCatching { JSONObject(file.readText()) }.getOrNull()

    private fun write(file: File, json: JSONObject) {
        val temporary = File(folder, "${file.name}.new")
        temporary.writeText(json.toString())
        if (!temporary.renameTo(file)) throw IOException("Couldn't save ${file.name}")
    }
}

private fun Session.toJson() = json(
    "access" to accessToken, "refresh" to refreshToken, "expires" to expiresAt,
    "user" to userId, "email" to email, "name" to name,
)

private fun sessionFrom(json: JSONObject): Session? = runCatching {
    Session(
        json.getString("access"), json.getString("refresh"), json.getLong("expires"),
        json.getString("user"), json.getString("email"), json.getString("name"),
    )
}.getOrNull()

private fun Account.toJson() = json(
    "log" to JSONObject().apply { log.forEach { (day, parts) -> put("$day", parts.encode()) } },
    "name" to name,
    "unsentDays" to JSONArray(unsentDays.map { "$it" }),
    "unsentSettings" to unsentSettings,
    "unsentName" to unsentName,
).apply { settings?.let { put("settings", it.toJson()) } }

private fun accountFrom(json: JSONObject): Account? = runCatching {
    val log = json.getJSONObject("log")
    val unsent = json.getJSONArray("unsentDays")
    Account(
        log = log.keys().asSequence().associate { LocalDate.parse(it) to parseParts(log.getString(it)) },
        settings = json.optJSONObject("settings")?.let(::settingsFrom),
        name = json.optString("name"),
        unsentDays = (0 until unsent.length()).map { LocalDate.parse(unsent.getString(it)) }.toSet(),
        unsentSettings = json.optBoolean("unsentSettings"),
        unsentName = json.optBoolean("unsentName"),
    )
}.getOrNull()
