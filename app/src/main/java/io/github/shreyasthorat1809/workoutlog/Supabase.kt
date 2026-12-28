package io.github.shreyasthorat1809.workoutlog

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Same project as the web app. The publishable key is meant to be public; the database rules protect the data. */
const val SUPABASE_URL = "https://gvasokfywsudsaepljwp.supabase.co"
const val SUPABASE_KEY = "sb_publishable_8HktfHOcYhUxCZh8jVmSMQ_QNjTZXLH"

/** Emailed links open the web app, which already handles confirming and choosing a new password. */
const val WEB_APP = "https://workout-tracker-sepia-pi.vercel.app/"

/** Where Google sign-in returns to. Must be listed under Redirect URLs in Supabase. */
const val LOGIN_RETURN = "workoutlog://login"

class Reply(val status: Int, val body: String)

fun interface Http {
    /** Throws [IOException] when the server can't be reached. */
    suspend fun send(method: String, path: String, token: String?, body: String?, prefer: String?): Reply
}

class UrlHttp : Http {
    override suspend fun send(method: String, path: String, token: String?, body: String?, prefer: String?): Reply =
        withContext(Dispatchers.IO) {
            val connection = URL(SUPABASE_URL + path).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("apikey", SUPABASE_KEY)
                if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
                if (prefer != null) connection.setRequestProperty("Prefer", prefer)
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val status = connection.responseCode
                val stream = if (status < 400) connection.inputStream else connection.errorStream
                Reply(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                connection.disconnect()
            }
        }
}

/** The server answered, but said no. */
class ServerException(val status: Int, val code: String) : Exception("$status $code")

data class Session(
    val accessToken: String,
    val refreshToken: String,
    /** Seconds since 1970. */
    val expiresAt: Long,
    val userId: String,
    val email: String,
    val name: String,
)

/** The few Supabase calls this app needs. */
class Supabase(private val http: Http, private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {

    suspend fun signIn(email: String, password: String): Session =
        session(auth("POST", "token?grant_type=password", json("email" to email, "password" to password)))

    /** Null means a confirmation email is on its way. */
    suspend fun signUp(email: String, password: String): Session? {
        val reply = auth("POST", "signup?redirect_to=${encoded(WEB_APP)}", json("email" to email, "password" to password))
        if (reply.has("access_token")) return session(reply)
        // For an email that already has an account, Supabase sends no error and no email, only a
        // stand-in user without identities.
        val user = reply.optJSONObject("user") ?: reply
        if ((user.optJSONArray("identities")?.length() ?: 0) == 0) throw ServerException(422, "email_exists")
        return null
    }

    suspend fun sendPasswordLink(email: String) {
        auth("POST", "recover?redirect_to=${encoded(WEB_APP)}", json("email" to email))
    }

    fun googleUrl(challenge: String): String =
        "$SUPABASE_URL/auth/v1/authorize?provider=google&redirect_to=${encoded(LOGIN_RETURN)}" +
            "&code_challenge=$challenge&code_challenge_method=s256"

    suspend fun exchange(code: String, verifier: String): Session =
        session(auth("POST", "token?grant_type=pkce", json("auth_code" to code, "code_verifier" to verifier)))

    suspend fun refresh(refreshToken: String): Session =
        session(auth("POST", "token?grant_type=refresh_token", json("refresh_token" to refreshToken)))

    suspend fun signOut(token: String) {
        auth("POST", "logout?scope=local", null, token)
    }

    suspend fun name(token: String): String = displayName(auth("GET", "user", null, token))

    suspend fun saveName(token: String, name: String) {
        auth("PUT", "user", JSONObject().put("data", json("display_name" to name)), token)
    }

    suspend fun workouts(token: String): WorkoutLog = buildMap {
        var from = 0
        while (true) { // the server returns at most 1000 rows at a time
            val rows = JSONArray(rest("GET", "workouts?select=day,parts&order=day&limit=$PAGE&offset=$from", token))
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val parts = parseParts(row.getString("parts"))
                if (parts.isNotEmpty()) put(LocalDate.parse(row.getString("day")), parts)
            }
            if (rows.length() < PAGE) break
            from += PAGE
        }
    }

    suspend fun saveWorkout(token: String, day: LocalDate, parts: Set<Part>) {
        if (parts.isEmpty()) rest("DELETE", "workouts?day=eq.$day", token)
        else rest("POST", "workouts", token, json("day" to "$day", "parts" to parts.encode()), UPSERT)
    }

    suspend fun settings(token: String): Settings? {
        val rows = JSONArray(rest("GET", "settings?select=body,parts,week&limit=1", token))
        if (rows.length() == 0) return null
        return settingsFrom(rows.getJSONObject(0))
    }

    suspend fun saveSettings(token: String, settings: Settings) {
        rest("POST", "settings", token, settings.toJson(), UPSERT)
    }

    private suspend fun auth(method: String, path: String, body: JSONObject?, token: String? = null): JSONObject {
        val text = send(method, "/auth/v1/$path", token, body, null)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private suspend fun rest(method: String, path: String, token: String, body: JSONObject? = null, prefer: String? = null): String =
        send(method, "/rest/v1/$path", token, body, prefer)

    private suspend fun send(method: String, path: String, token: String?, body: JSONObject?, prefer: String?): String {
        val reply = http.send(method, path, token, body?.toString(), prefer)
        if (reply.status < 400) return reply.body
        val error = runCatching { JSONObject(reply.body) }.getOrDefault(JSONObject())
        // A gateway error is the network's fault as far as the person using the app is concerned.
        if (reply.status in 502..504) throw IOException("Server unavailable: ${reply.status}")
        throw ServerException(reply.status, error.optString("error_code").ifEmpty { error.optString("code") })
    }

    private fun session(reply: JSONObject): Session {
        val user = reply.getJSONObject("user")
        return Session(
            accessToken = reply.getString("access_token"),
            refreshToken = reply.getString("refresh_token"),
            expiresAt = now() + reply.optLong("expires_in", 3600),
            userId = user.getString("id"),
            email = user.optString("email"),
            name = displayName(user),
        )
    }

    /** Google fills in `name`; the person's own choice is kept apart so signing in can't replace it. */
    private fun displayName(user: JSONObject): String {
        val data = user.optJSONObject("user_metadata") ?: return ""
        return data.optString("display_name").ifEmpty { data.optString("name") }.take(40)
    }

    private companion object {
        const val PAGE = 1000
        const val UPSERT = "resolution=merge-duplicates,return=minimal"
        fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8")
    }
}

internal fun json(vararg pairs: Pair<String, Any>) = JSONObject().apply { pairs.forEach { (key, value) -> put(key, value) } }

internal fun Settings.toJson() = json(
    "body" to if (female) "female" else "male",
    "parts" to parts.encode(),
    "week" to if (mondayFirst) "mon" else "sun",
)

internal fun settingsFrom(json: JSONObject) = Settings(
    female = json.optString("body") == "female",
    parts = parseParts(json.optString("parts")).ifEmpty { Part.entries.toSet() },
    mondayFirst = json.optString("week") != "sun",
)
