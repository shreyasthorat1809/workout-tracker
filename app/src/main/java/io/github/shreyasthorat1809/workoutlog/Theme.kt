package io.github.shreyasthorat1809.workoutlog

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

class Palette(
    val background: Color,
    val card: Color,
    val raised: Color,
    val ink: Color,
    val muted: Color,
    val dotOff: Color,
    val line: Color,
    val red: Color,
    val skin: Color,
    val muscle: Color,
    val hair: Color,
    val face: Color,
)

private val Light = Palette(
    background = Color(0xFFECECEC), card = Color(0xFFFAFAFA), raised = Color(0xFFE4E4E4),
    ink = Color(0xFF0B0B0B), muted = Color(0xFF636363), dotOff = Color(0xFFCBCBCB),
    line = Color(0xFFCFCFCF), red = Color(0xFFD71921),
    skin = Color(0xFFBCBCBC), muscle = Color(0xFF363636), hair = Color(0xFF6C6C6C), face = Color(0xFFA3A3A3),
)
private val Dark = Palette(
    background = Color(0xFF000000), card = Color(0xFF151515), raised = Color(0xFF292929),
    ink = Color(0xFFF4F4F4), muted = Color(0xFF9B9B9B), dotOff = Color(0xFF3D3D3D),
    line = Color(0xFF3A3A3A), red = Color(0xFFEE2A33),
    skin = Color(0xFF858585), muscle = Color(0xFF2B2B2B), hair = Color(0xFF565656), face = Color(0xFF9C9C9C),
)

/** Behind white text, so it is the same in both themes. */
val SelectedRed = Color(0xFFD71921)

val LocalPalette = staticCompositionLocalOf { Dark }

@OptIn(ExperimentalTextApi::class)
private fun geist(weight: FontWeight) =
    Font(R.font.geist, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Geist = FontFamily(geist(FontWeight.Normal), geist(FontWeight.Medium))

/** The dot-matrix face. It only holds up large, so it is kept to display sizes. */
@OptIn(ExperimentalTextApi::class)
val Doto = FontFamily(
    Font(
        R.font.doto,
        FontWeight.Black,
        variationSettings = FontVariation.Settings(FontVariation.weight(900), FontVariation.Setting("ROND", 100f)),
    ),
)

@Composable
fun WorkoutTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = palette.ink, onPrimary = palette.card,
            background = palette.background, onBackground = palette.ink,
            surface = palette.card, onSurface = palette.ink, onSurfaceVariant = palette.muted,
            surfaceContainerLow = palette.card, error = palette.red,
        ),
    ) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalTextStyle provides TextStyle(fontFamily = Geist, fontSize = 16.sp, lineHeight = 22.sp, color = palette.ink),
            content = content,
        )
    }
}
