package io.github.shreyasthorat1809.workoutlog

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses each screen like a person would, and leaves a picture of it in build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w393dp-h852dp-xhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View

    private val today = LocalDate.of(2026, 12, 28)
    private val sample = mapOf(
        1 to "cst", 2 to "bi", 4 to "qhg", 6 to "r", 8 to "c", 9 to "bif", 11 to "w", 14 to "st", 16 to "qv", 18 to "bir", 21 to "co", 23 to "h", 26 to "s",
    ).entries.associate { (day, parts) -> LocalDate.of(2026, 12, day) to parseParts(parts) }

    private fun show(dark: Boolean = true, content: @Composable () -> Unit) = compose.setContent {
        view = LocalView.current
        WorkoutTheme(dark, content)
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private var account by mutableStateOf(Account(sample, Settings(), "Sam"))
    private var filter by mutableStateOf<Part?>(null)
    private fun home(dark: Boolean = true, problem: String? = null) = show(dark) {
        HomeScreen(
            account, account.settings!!, today, problem,
            onSave = { day, parts -> account = account.copy(log = account.log.with(day, parts)) },
            onProfile = {}, filter = filter, onFilter = {},
        )
    }

    @Test @Config(qualifiers = "w393dp-h1720dp-xhdpi") fun homeDark() { home(); picture("home-dark") }

    @Test @Config(qualifiers = "w393dp-h1720dp-xhdpi") fun homeLight() {
        account = account.copy(settings = Settings(female = true, mondayFirst = false))
        home(dark = false)
        compose.onNodeWithContentDescription("December 11, Full Body").performClick()
        picture("home-light-full-body")
    }

    @Test @Config(qualifiers = "w393dp-h1720dp-xhdpi") fun homeFiltered() { filter = Part.BACK; home(); picture("home-filtered") }

    @Test @Config(qualifiers = "w320dp-h1720dp-xhdpi") fun homeSmallPhoneBigText() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        home(problem = "You're offline")
        compose.onNodeWithText("Add today's workout").performClick()
        picture("home-small-big-text")
    }

    @Test fun addEditAndRemove() {
        home()
        compose.onNodeWithText("Add today's workout").performClick()
        compose.onNodeWithText("Save workout").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Chest").performClick()
        compose.onNodeWithText("Cardio").performClick()
        picture("home-editing")
        compose.onNodeWithText("Save workout").assertIsEnabled().performClick()
        assertEquals("cr", account.log[today]!!.encode())
        compose.onNodeWithText("Edit today's workout").performClick()
        compose.onNodeWithText("Chest").performClick()
        compose.onNodeWithText("Cardio").performClick()
        compose.onNodeWithText("Remove workout").performScrollTo().performClick()
        assertEquals(sample, account.log)
    }

    @Test fun otherDaysAndMonths() {
        home()
        compose.onNodeWithContentDescription("December 26, Shoulders").performScrollTo().performClick()
        compose.onNodeWithText("Back to today").performScrollTo().assertIsDisplayed()
        picture("home-past-day")
        compose.onNodeWithContentDescription("December 29").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithContentDescription("0 workouts in November").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Back to today").performScrollTo().performClick()
        compose.onNodeWithText("December 2026").performScrollTo().assertIsDisplayed()
    }

    @Test fun signIn() {
        var sent = ""
        show { AuthScreen(AuthView.SIGN_IN, "", "Wrong email or password.", false, {}, { email, password -> sent = "$email/$password" }, {}) }
        compose.onNodeWithContentDescription("Email").performTextInput(" a@test.example ")
        compose.onNodeWithContentDescription("Password").performTextInput("secret-1")
        picture("sign-in")
        compose.onNodeWithText("Continue with Google").assertIsEnabled()
        compose.onNodeWithText("Show").performClick()
        compose.onNodeWithText("Hide").assertIsDisplayed()
        compose.onAllNodesWithTextAt("Sign in").performClick()
        assertEquals("a@test.example/secret-1", sent)
    }

    // The title says "Sign in" too; the button is the last one.
    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextAt(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).let { it[it.fetchSemanticsNodes().lastIndex] }

    @Test fun createAccountLight() {
        show(dark = false) { AuthScreen(AuthView.SIGN_UP, "", "", false, {}, { _, _ -> }, {}) }
        picture("create-account-light")
    }

    @Test fun setup() {
        var name = ""
        var done: Settings? = null
        show { SetupFlow("", { name = it }, { done = it }) }
        compose.onNodeWithText("Continue").assertIsNotEnabled()
        compose.onNodeWithText("Female").performClick()
        picture("setup-1-gender")
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithContentDescription("Name").performTextInput("Sam")
        picture("setup-2-name")
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Start").assertIsNotEnabled()
        compose.onNodeWithText("Chest").performClick()
        compose.onNodeWithText("Back").performClick()
        picture("setup-3-parts")
        compose.onNodeWithText("Start").performClick()
        assertEquals("Sam", name)
        assertEquals(Settings(female = true, parts = parseParts("cb")), done)
    }

    @Test fun profile() {
        show {
            Box(Modifier.background(LocalPalette.current.card).padding(top = 24.dp)) {
                ProfileMenu("Sam", "sam@test.example", Settings(), true, "", "1.7", {}, {}, {}, {}, {}, {})
            }
        }
        picture("profile")
    }

    @Test fun update() {
        var step by mutableStateOf(UpdateStep.ASK)
        show { Box(Modifier.padding(24.dp)) { UpdateCard("1.8", step, 42, { step = UpdateStep.DOWNLOADING }, { step = UpdateStep.HIDDEN }, {}) } }
        picture("update")
        compose.onNodeWithText("Update").performClick()
        compose.onNodeWithText("Downloading 42%").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(UpdateStep.HIDDEN, step)
        step = UpdateStep.INSTALLING // never a dead end: there is always a way to try again
        picture("update-installing")
        compose.onNodeWithText("Download in browser instead").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(UpdateStep.DOWNLOADING, step)
    }

    @Test fun greeting() {
        var shown by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        show(dark = false) { if (shown) GreetingScreen("Welcome back, Sam!") { shown = false } }
        compose.mainClock.advanceTimeBy(1000)
        picture("greeting")
        compose.onNodeWithContentDescription("Welcome back, Sam!").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2300)
        assertEquals("leaves by itself", false, shown)
    }

    @Test fun greetingSkips() {
        var shown by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        show { if (shown) GreetingScreen("Welcome back, Sam!") { shown = false } }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Welcome back, Sam!").performClick()
        compose.mainClock.advanceTimeBy(100)
        assertEquals("a tap skips it", false, shown)
    }

    @Test fun filterMenu() {
        show { Box(Modifier.background(LocalPalette.current.card).padding(top = 24.dp)) { FilterMenu(Part.entries.toSet(), Part.BACK) {} } }
        picture("filter")
    }
}
