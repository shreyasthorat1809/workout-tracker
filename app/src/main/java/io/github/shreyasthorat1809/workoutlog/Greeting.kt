package io.github.shreyasthorat1809.workoutlog

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// % is where the name goes.
private val Morning = listOf(
    "Good morning%!",
    "Rise and grind%.",
    "Morning%!",
    "Ready to get those early gains%?",
    "Let's start the day strong%.",
    "Fresh day, fresh workout%.",
    "Wake up and move%.",
    "Good morning%—let's go.",
    "Ready to sweat%?",
    "First win of the day: showing up%.",
    "Morning energy%! Let's go.",
    "Up and at 'em%.",
    "Time to wake those muscles up%.",
    "New day, new PR%.",
    "Coffee, stretch, crush it%.",
    "Start your morning right%.",
    "Sun's up—time to work%.",
    "Good morning%! Let's get it.",
    "Make today count%.",
    "Morning%! What are we training today?",
)

private val Afternoon = listOf(
    "Good afternoon%!",
    "Midday boost incoming%.",
    "Shake off the afternoon slump%.",
    "Halfway through the day—let's move%.",
    "Good afternoon%—ready to lift?",
    "Beat the clock and hit your session%.",
    "Afternoon grind time%.",
    "Need an energy reset%? Let's go.",
    "Keep the momentum going%.",
    "Great time for a workout%.",
    "Power through the afternoon%.",
    "Good afternoon%! Let's get after it.",
    "Lunch break gains%?",
    "Time to recharge with some movement%.",
    "Stay locked in this afternoon%.",
    "Step away from the screen and move%.",
    "Afternoon check-in%—ready?",
    "Push through the midday%.",
    "Let's make the afternoon count%.",
    "Good afternoon%—your body will thank you.",
)

private val Evening = listOf(
    "Good evening%!",
    "Time to unwind and work out%.",
    "Shake off the day's stress%.",
    "Evening session loading%...",
    "Finish the day strong%.",
    "Good evening%—ready to sweat?",
    "Leave today's stress on the floor%.",
    "End the day on a high note%.",
    "Evening grind%—let's go.",
    "Clocked out%? Time to clock in here.",
    "Good evening%—let's get moving.",
    "Sweat now, sleep better tonight%.",
    "One last push for the day%.",
    "Prime time for a workout%.",
    "Let's wrap up the day right%.",
    "Evening energy%—let's use it.",
    "Now it's your time%.",
    "Nightfall gains%.",
    "Ready for an evening lift%?",
)

private val LateNight = listOf(
    "Still up%? Let's get it.",
    "Late night session%—respect.",
    "Night owl mode activated%.",
    "Burning the midnight oil%?",
    "Quiet hours, loud effort%.",
    "Up late%? Make it count.",
    "Better late than never%.",
    "Midnight gains%.",
    "No bedtime for dedication%.",
    "Keep it quick, keep it solid%.",
)

private val Anytime = listOf(
    "Hey%!",
    "Welcome back%!",
    "Glad you're here%.",
    "Ready to move%?",
    "Let's get to work%.",
    "You showed up%—that's half the battle.",
    "Time to level up%.",
    "Progress over perfection%.",
    "One rep at a time%.",
    "Future you will thank you%.",
    "Let's build the habit%.",
    "Ready when you are%.",
    "Small steps, big results%.",
    "Consistency is king%.",
    "Let's crush it today%.",
    "Feeling strong today%?",
    "Time to focus on you%.",
    "No excuses, just results%.",
    "Keep the streak alive%.",
    "Just start%—the rest follows.",
    "Lock in%.",
    "Let's make it happen%.",
    "Every workout counts%.",
    "Strong mind, strong body%.",
    "Ready to break a sweat%?",
    "Don't stop now%.",
    "You've got this%.",
    "Time to earn it%.",
    "Show up for yourself today%.",
    "Let's go%!",
)

/** A line for this time of day, never the same one twice in a row. The % is still in it. */
fun pickGreeting(hour: Int, last: String?, random: Random = Random): String {
    val now = when (hour) {
        in 5..11 -> Morning
        in 12..16 -> Afternoon
        in 17..21 -> Evening
        else -> LateNight
    }
    return ((if (random.nextInt(3) < 2) now else Anytime) - listOfNotNull(last).toSet()).random(random)
}

/** Uses the first name only, and reads just as well without one. */
fun addressed(greeting: String, name: String): String {
    val first = name.trim().substringBefore(' ').take(20)
    return greeting.replace("%", if (first.isEmpty()) "" else ", $first")
}

private class Dot(val x: Int, val y: Int, val red: Boolean)

/** The dumbbell from the app icon, counted in dots from its middle. */
private val Dumbbell = buildList {
    for (side in listOf(-1, 1)) {
        for (y in -1..1) add(Dot(3 * side, y, false))
        for (y in -2..2) add(Dot(2 * side, y, false))
    }
    for (x in -1..1) add(Dot(x, 0, true))
}

private const val LIFT = 600f
private const val LAND = 1400f
private const val END = 2150f

private val STEP = 22.dp

private fun part(time: Float, start: Float, length: Float) = ((time - start) / length).coerceIn(0f, 1f)

/** Where the dumbbell sits, and where both ripples start. */
private fun DrawScope.middle() = Offset(size.width / 2, size.height / 2 - 56.dp.toPx())

/** Goes through a grid of dots that covers the screen and lines up with the dumbbell. */
private inline fun DrawScope.eachDot(use: (at: Offset, distance: Float) -> Unit) {
    val centre = middle()
    val step = STEP.toPx()
    val across = ceil(size.width / 2 / step).toInt()
    val down = ceil((size.height - centre.y) / step).toInt()
    for (x in -across..across) for (y in -down..down) {
        val at = Offset(centre.x + x * step, centre.y + y * step)
        use(at, hypot(at.x - centre.x, at.y - centre.y))
    }
}

/** The second ripple. Bright dots lead it, and behind them holes grow until they join up and only the app is left. */
private fun DrawScope.openUp(progress: Float, ink: Color) {
    val step = STEP.toPx()
    val band = 6 * step
    val corner = hypot(size.width / 2, size.height - middle().y) + step
    val front = progress * progress * (corner + band) + progress * (1 - progress) * corner * .5f
    // Everything well behind the front is open already.
    if (front > band) drawCircle(Color.Black, front - band, middle(), blendMode = BlendMode.Clear)
    eachDot { at, distance ->
        val behind = front - distance
        if (behind > 0 && behind < band + step) {
            // At .75 of a step, neighbouring holes cover the corners between them.
            drawCircle(Color.Black, (behind / band).coerceAtMost(1f) * .75f * step, at, blendMode = BlendMode.Clear)
        } else if (behind > -3 * step && behind <= 0) {
            val near = 1 + behind / (3 * step)
            drawCircle(ink, 3.dp.toPx() * near, at, alpha = near)
        }
    }
}

/** Shown once when the app is opened: the dumbbell builds itself and does one rep while the greeting is typed, then a ripple opens the app. Tap to skip. */
@Composable
fun GreetingScreen(greeting: String, onDone: () -> Unit) {
    val palette = LocalPalette.current
    val time = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (ValueAnimator.areAnimatorsEnabled()) {
            time.animateTo(END, tween(END.toInt(), easing = LinearEasing))
            reveal.animateTo(1f, tween(800, easing = LinearEasing))
        } else { // animations are turned off on this phone, so only show the words
            time.snapTo(END)
            delay(1200)
        }
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } // so the holes show the app, not black
            .drawWithContent {
                drawContent()
                if (reveal.value > 0) openUp(reveal.value, palette.ink)
            }
            .background(palette.background)
            .clickable(interactionSource = null, indication = null, onClick = onDone)
            .clearAndSetSemantics { contentDescription = greeting },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val now = time.value
            val centre = middle()
            val step = STEP.toPx()

            // Setting the weight down sends a ring through a grid of faint dots.
            val ring = (now - LAND) * .75f * density
            if (ring > 0) {
                eachDot { at, distance ->
                    val near = 1 - abs(distance - ring) / (3.5f * step)
                    if (near > 0) drawCircle(palette.muted, 2.5.dp.toPx() * near, at, alpha = near * .7f * (1 - part(now, LAND, END - LAND)))
                }
            }

            Dumbbell.forEach { dot ->
                val out = abs(dot.x)
                val pop = part(now, out * 80f + abs(dot.y) * 40f, 260f)
                val grown = pop * (1 + .5f * sin(pop * PI.toFloat())) // swells a little before it settles
                // The ends follow the middle a moment later, so the bar bends like a loaded one.
                val rep = part(now, LIFT + out * 35f, LAND - LIFT - 105f)
                val height = sin(rep * PI.toFloat()).let { it * it * (3 - 2 * it) } * 52.dp.toPx()
                drawCircle(
                    if (dot.red) palette.red else palette.ink, 9.dp.toPx() * grown,
                    Offset(centre.x + dot.x * step, centre.y + dot.y * step - height),
                )
            }
        }
        val typed by remember(greeting) { derivedStateOf { (part(time.value, 450f, 850f) * greeting.length).toInt() } }
        val size = with(LocalDensity.current) { 28.dp.toSp() }
        Text(
            buildAnnotatedString { // the letters to come already take up their space, so nothing jumps
                append(greeting.take(typed))
                withStyle(SpanStyle(Color.Transparent)) { append(greeting.drop(typed)) }
            },
            Modifier.offset(y = 76.dp).widthIn(max = 400.dp).fillMaxWidth().padding(horizontal = 32.dp),
            fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = size, lineHeight = size * 1.2f, letterSpacing = (-.05).em,
            textAlign = TextAlign.Center,
        )
    }
}
