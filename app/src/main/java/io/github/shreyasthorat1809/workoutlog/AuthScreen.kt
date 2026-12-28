package io.github.shreyasthorat1809.workoutlog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A centred column that scrolls when the screen, or the space above the keyboard, is too short. */
@Composable
fun CentredPage(content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(LocalPalette.current.background).safeDrawingPadding(),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun PageText(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
    color = LocalPalette.current.muted, textAlign = TextAlign.Center,
)

@Composable
fun AuthScreen(
    view: AuthView,
    message: String,
    error: String,
    busy: Boolean,
    onView: (AuthView) -> Unit,
    onSubmit: (email: String, password: String) -> Unit,
    onGoogle: () -> Unit,
) = CentredPage {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable(view) { mutableStateOf("") }
    val hasPassword = view == AuthView.SIGN_IN || view == AuthView.SIGN_UP
    val ready = !busy && '@' in email && (!hasPassword || password.isNotEmpty())
    val submit = { if (ready) onSubmit(email.trim(), password) }

    ScreenTitle(
        when (view) {
            AuthView.SIGN_IN -> "Sign in"
            AuthView.SIGN_UP -> "Create account"
            AuthView.FORGOT -> "Reset password"
            AuthView.SENT -> "Check your email"
        },
    )
    PageText(
        when (view) {
            AuthView.SIGN_IN -> "Your workouts are saved to your account."
            AuthView.SIGN_UP -> "Your workouts are private to your account."
            AuthView.FORGOT -> "We'll email you a link to set a new one."
            AuthView.SENT -> message
        },
    )
    if (view != AuthView.SENT) {
        Field(
            "Email", email, { email = it },
            KeyboardOptions(KeyboardCapitalization.None, false, KeyboardType.Email, if (hasPassword) ImeAction.Next else ImeAction.Done),
            onDone = { submit() },
            fills = ContentType.EmailAddress,
        )
        if (hasPassword) Field(
            "Password", password, { password = it },
            KeyboardOptions(KeyboardCapitalization.None, false, KeyboardType.Password, ImeAction.Done),
            onDone = { submit() },
            fills = if (view == AuthView.SIGN_UP) ContentType.NewPassword else ContentType.Password,
            hint = if (view == AuthView.SIGN_UP) "At least 8 characters" else null,
        )
        if (error.isNotEmpty()) Text(
            error, Modifier.fillMaxWidth().padding(bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            textAlign = TextAlign.Center,
        )
        PillButton(
            when {
                busy -> "One moment…"
                view == AuthView.SIGN_IN -> "Sign in"
                view == AuthView.SIGN_UP -> "Create account"
                else -> "Send link"
            },
            Modifier.fillMaxWidth(), enabled = ready, onClick = { submit() },
        )
        if (hasPassword) {
            Text("or", Modifier.padding(vertical = 12.dp), color = LocalPalette.current.muted, fontSize = 14.sp)
            GoogleButton(!busy, onGoogle)
        }
    }
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
        if (view == AuthView.SIGN_IN) {
            LinkButton("Create an account") { onView(AuthView.SIGN_UP) }
            LinkButton("Forgot password?") { onView(AuthView.FORGOT) }
        } else LinkButton("Back to sign in") { onView(AuthView.SIGN_IN) }
    }
}

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).background(LocalPalette.current.raised)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
) {
    Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp))
    Spacer(Modifier.width(10.dp))
    Text("Continue with Google", fontWeight = FontWeight.Medium)
}

@Composable
fun LoadingScreen(problem: String?, onRetry: () -> Unit, onSignOut: () -> Unit) = CentredPage {
    if (problem == null) {
        ScreenTitle("Workout log")
        PageText("Loading…")
    } else {
        ScreenTitle("Couldn't load")
        PageText("$problem. Check your connection and try again.")
        PillButton("Try again", Modifier.fillMaxWidth(), onClick = onRetry)
        LinkButton("Sign out", onSignOut)
    }
}
