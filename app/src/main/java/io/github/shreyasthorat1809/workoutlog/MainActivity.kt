package io.github.shreyasthorat1809.workoutlog

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleLink(intent)
            model.greet()
        }
        setContent {
            val dark = model.dark ?: isSystemInDarkTheme()
            LaunchedEffect(dark) { // the status bar icons follow the app's theme, not the phone's
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            WorkoutTheme(dark) {
                App(model, dark, ::openInBrowser)
                val greeting = model.greeting
                if (greeting != null) GreetingScreen(greeting, model::greeted) else UpdateDialog(model.updater)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }

    override fun onPause() {
        super.onPause()
        model.pause()
    }

    private fun handleLink(intent: Intent) {
        intent.data?.takeIf { it.scheme == "workoutlog" }?.let(model::returnFromGoogle)
    }

    private fun openInBrowser(page: Uri) {
        try {
            CustomTabsIntent.Builder().build().launchUrl(this, page)
        } catch (e: ActivityNotFoundException) {
            model.noBrowser()
        }
    }
}

private enum class Overlay { NONE, PROFILE, FILTER, NAME, PARTS }

@Composable
private fun App(model: AppModel, dark: Boolean, openInBrowser: (Uri) -> Unit) {
    val session by model.session.collectAsState()
    val account by model.account.collectAsState()
    val signedIn = session
    val mine = account
    val settings = mine?.settings
    when {
        signedIn == null -> {
            BackHandler(model.authView != AuthView.SIGN_IN) { model.showAuth(AuthView.SIGN_IN) }
            AuthScreen(
                model.authView, model.authMessage, model.authError, model.busy, model::showAuth,
                onSubmit = { email, password ->
                    when (model.authView) {
                        AuthView.SIGN_IN -> model.signIn(email, password)
                        AuthView.SIGN_UP -> model.signUp(email, password)
                        else -> model.sendPasswordLink(email)
                    }
                },
                onGoogle = { openInBrowser(model.googleUrl()) },
            )
        }
        mine == null -> LoadingScreen(model.syncProblem, model::sync, model::signOut)
        settings == null -> key(signedIn.userId) { SetupFlow(mine.name, model::saveName, model::saveSettings) }
        else -> key(signedIn.userId) { Dashboard(model, mine, settings, signedIn.email, dark) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dashboard(model: AppModel, account: Account, settings: Settings, email: String, dark: Boolean) {
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var chosenFilter by rememberSaveable { mutableStateOf<Part?>(null) }
    val filter = chosenFilter?.takeIf { it in settings.parts }
    val close = { overlay = Overlay.NONE }

    BackHandler(overlay == Overlay.NAME || overlay == Overlay.PARTS) { close() }
    when (overlay) {
        Overlay.NAME -> return NamePage("Edit profile", account.name, "Save") { model.saveName(it); close() }
        Overlay.PARTS -> return PartsPage(settings.parts, "Done") { model.saveSettings(settings.copy(parts = it)); close() }
        else -> {}
    }
    HomeScreen(
        account, settings, model.today, model.syncProblem, model::saveWorkout,
        onProfile = { model.clearSignOutProblem(); overlay = Overlay.PROFILE },
        filter = filter,
        onFilter = { overlay = Overlay.FILTER },
    )
    if (overlay == Overlay.PROFILE || overlay == Overlay.FILTER) ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalPalette.current.card,
    ) {
        if (overlay == Overlay.FILTER) FilterMenu(settings.parts, filter) { chosenFilter = it; close() }
        else ProfileMenu(
            account.name, email, settings, dark, model.signOutProblem,
            version = model.updater.version,
            onUpdate = if (model.updater.release == null) null else ({ close(); model.updater.ask() }),
            onEditName = { overlay = Overlay.NAME },
            onTheme = model::chooseTheme,
            onSettings = model::saveSettings,
            onEditParts = { overlay = Overlay.PARTS },
            onSignOut = model::signOut,
        )
    }
}
