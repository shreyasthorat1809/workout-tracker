package io.github.shreyasthorat1809.workoutlog

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/** Answers like the Supabase project does, keeping each user's rows apart. */
class FakeServer : Http {
    class User(val id: String, val email: String, var password: String) {
        val meta = JSONObject()
        val workouts = sortedMapOf<String, String>()
        var settings: JSONObject? = null
    }

    val users = mutableListOf<User>()
    private val access = mutableMapOf<String, User>()
    private val refresh = mutableMapOf<String, User>()
    private var count = 0
    var offline = false
    var confirmEmail = false
    var refreshes = 0
    /** Runs just before a request is answered. */
    var before: (String) -> Unit = {}

    fun expireAccess() = access.clear()
    fun endSessions() { access.clear(); refresh.clear() }

    override suspend fun send(method: String, path: String, token: String?, body: String?, prefer: String?): Reply {
        if (offline) throw IOException("offline")
        before("$method $path")
        val json = body?.let(::JSONObject) ?: JSONObject()
        val route = path.substringBefore('?')
        val query = path.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        return when (route) {
            "/auth/v1/signup" -> {
                val taken = users.any { it.email == json.getString("email") }
                if (taken && !confirmEmail) return error(422, "user_already_exists")
                val user = User("user-${users.size + 1}", json.getString("email"), json.getString("password"))
                if (!taken) users += user
                if (confirmEmail) Reply(200, describe(user).put("identities", JSONArray(if (taken) emptyList<String>() else listOf("email"))).toString())
                else session(user)
            }
            "/auth/v1/token" -> when (query["grant_type"]) {
                "password" -> users.find { it.email == json.getString("email") && it.password == json.getString("password") }
                    ?.let(::session) ?: error(400, "invalid_credentials")
                "refresh_token" -> {
                    refreshes++
                    refresh.remove(json.getString("refresh_token"))?.let(::session) ?: error(400, "refresh_token_not_found")
                }
                else -> error(404, "flow_state_not_found")
            }
            "/auth/v1/logout" -> Reply(204, "")
            else -> {
                val user = access[token] ?: return error(401, "PGRST301")
                private(method, route, query, json, user)
            }
        }
    }

    private fun private(method: String, route: String, query: Map<String, String>, json: JSONObject, user: User): Reply = when {
        route == "/auth/v1/user" -> {
            json.optJSONObject("data")?.let { data -> data.keys().forEach { user.meta.put(it, data.get(it)) } }
            Reply(200, describe(user).toString())
        }
        route == "/rest/v1/workouts" && method == "GET" -> {
            val rows = user.workouts.entries.drop(query.getValue("offset").toInt()).take(minOf(1000, query.getValue("limit").toInt()))
            Reply(200, JSONArray(rows.map { JSONObject().put("day", it.key).put("parts", it.value) }).toString())
        }
        route == "/rest/v1/workouts" && method == "DELETE" -> { user.workouts.remove(query.getValue("day").removePrefix("eq.")); Reply(204, "") }
        route == "/rest/v1/workouts" -> { user.workouts[json.getString("day")] = json.getString("parts"); Reply(201, "") }
        route == "/rest/v1/settings" && method == "GET" -> Reply(200, JSONArray(listOfNotNull(user.settings)).toString())
        else -> { user.settings = json; Reply(201, "") }
    }

    private fun error(status: Int, code: String) = Reply(status, JSONObject().put("error_code", code).toString())
    private fun describe(user: User) = JSONObject().put("id", user.id).put("email", user.email).put("user_metadata", user.meta)
    private fun session(user: User): Reply {
        val n = ++count
        access["access-$n"] = user
        refresh["refresh-$n"] = user
        return Reply(200, JSONObject().put("access_token", "access-$n").put("refresh_token", "refresh-$n").put("expires_in", 3600).put("user", describe(user)).toString())
    }
}
