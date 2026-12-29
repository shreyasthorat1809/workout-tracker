package io.github.shreyasthorat1809.workoutlog

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch

enum class AuthView { SIGN_IN, SIGN_UP, FORGOT, SENT }

class AppModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val api = Supabase(UrlHttp())
    private val repository = Repository(api, app.filesDir)
    val session = repository.session
    val account = repository.account
    val updater = Updater(app, viewModelScope)

    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set

    /** Null follows the phone. */
    var dark: Boolean? by mutableStateOf(if (prefs.contains("dark")) prefs.getBoolean("dark", true) else null)
        private set

    /** Why the last sync failed, or null when all is well. */
    var syncProblem: String? by mutableStateOf(null)
        private set

    var authView by mutableStateOf(AuthView.SIGN_IN)
        private set
    var authMessage by mutableStateOf("")
        private set
    var authError by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var signOutProblem by mutableStateOf("")
        private set

    /** Set while the opening animation plays. */
    var greeting: String? by mutableStateOf(null)
        private set

    private val network = app.getSystemService(ConnectivityManager::class.java)
    private val whenOnline = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = sync()
    }

    init {
        network.registerDefaultNetworkCallback(whenOnline)
    }

    override fun onCleared() = network.unregisterNetworkCallback(whenOnline)

    fun resume() {
        today = LocalDate.now()
        sync()
        updater.shown()
    }

    fun pause() = updater.hidden()

    fun sync() {
        viewModelScope.launch {
            if (session.value == null) return@launch
            syncProblem = try {
                repository.sync()
                null
            } catch (e: IOException) {
                "You're offline"
            } catch (e: ServerException) {
                if (session.value == null) authError = "You've been signed out. Sign in again."
                "The server had a problem"
            }
        }
    }

    /** For people who are signed in and set up. Anyone else goes straight to the screen they need. */
    fun greet() {
        val mine = account.value
        if (mine?.settings == null) return
        val line = pickGreeting(LocalTime.now().hour, prefs.getString("greeting", null))
        prefs.edit().putString("greeting", line).apply()
        greeting = addressed(line, mine.name)
    }

    fun greeted() { greeting = null }

    fun chooseTheme(dark: Boolean) {
        this.dark = dark
        prefs.edit().putBoolean("dark", dark).apply()
    }

    fun saveWorkout(day: LocalDate, parts: Set<Part>) { repository.saveWorkout(day, parts); sync() }
    fun saveSettings(settings: Settings) { repository.saveSettings(settings); sync() }
    fun saveName(name: String) { repository.saveName(name); sync() }

    // ---- Signing in and out

    fun showAuth(view: AuthView) {
        authView = view
        authError = ""
    }

    fun signIn(email: String, password: String) = attempt { enter(api.signIn(email, password)) }

    fun signUp(email: String, password: String) {
        if (password.length < 8) { authError = "Use at least 8 characters for your password."; return }
        attempt {
            val session = api.signUp(email, password)
            if (session != null) enter(session)
            else sent("Open the link we sent to $email, then come back here and sign in. Check your spam folder if it doesn't arrive.")
        }
    }

    fun sendPasswordLink(email: String) = attempt {
        api.sendPasswordLink(email)
        sent("If $email has an account, a link to set a new password is on its way. Then come back here and sign in.")
    }

    /** The page to open in the browser. The secret half of the pair stays on the phone. */
    fun googleUrl(): Uri {
        authError = ""
        val flags = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        val verifier = Base64.encodeToString(ByteArray(48).also(SecureRandom()::nextBytes), flags)
        prefs.edit().putString("verifier", verifier).apply()
        val challenge = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return Uri.parse(api.googleUrl(Base64.encodeToString(challenge, flags)))
    }

    /** Google sends people back to workoutlog://login with a one-time code. */
    fun returnFromGoogle(link: Uri) {
        val verifier = prefs.getString("verifier", null) ?: return // not something this app started
        prefs.edit().remove("verifier").apply()
        val code = link.getQueryParameter("code")
        if (code == null) { authError = "Sign-in didn't finish. Try again."; return }
        attempt { enter(api.exchange(code, verifier)) }
    }

    fun noBrowser() { authError = "Install a browser to sign in with Google." }

    fun clearSignOutProblem() { signOutProblem = "" }

    fun signOut() {
        viewModelScope.launch {
            signOutProblem = ""
            showAuth(AuthView.SIGN_IN)
            if (!repository.signOut()) signOutProblem = "Some changes aren't saved online yet. Connect to the internet, then sign out."
        }
    }

    private fun enter(session: Session) {
        syncProblem = null
        showAuth(AuthView.SIGN_IN)
        repository.open(session)
        sync()
    }

    private fun sent(message: String) {
        authMessage = message
        showAuth(AuthView.SENT)
    }

    private fun attempt(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        authError = ""
        viewModelScope.launch {
            try {
                work()
            } catch (e: IOException) {
                authError = "Couldn't reach the server. Check your connection and try again."
            } catch (e: ServerException) {
                authError = explain(e.code)
            } finally {
                busy = false
            }
        }
    }

    private fun explain(code: String) = when (code) {
        "invalid_credentials" -> "Wrong email or password."
        "email_not_confirmed" -> "Confirm your email first. The link is in your inbox."
        "email_exists", "user_already_exists" -> "This email is already linked to an account. Sign in instead."
        "email_address_invalid", "validation_failed" -> "That email address doesn't look right."
        "email_address_not_authorized" -> "This app can't send email to that address yet."
        "weak_password" -> "Choose a longer or stronger password."
        "signup_disabled" -> "New accounts are turned off."
        "over_email_send_rate_limit" -> "Too many emails were sent. Try again in an hour."
        "over_request_rate_limit" -> "Too many tries. Wait a few minutes and try again."
        else -> "Something went wrong. Try again."
    }
}
