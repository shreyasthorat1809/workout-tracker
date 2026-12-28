package io.github.shreyasthorat1809.workoutlog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Dot-matrix text. Sized in dp because it is a graphic as much as it is text. */
@Composable
fun DotText(text: String, size: Dp, modifier: Modifier = Modifier, align: TextAlign? = null) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        text, modifier,
        textAlign = align,
        style = LocalTextStyle.current.merge(
            TextStyle(fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = fontSize, lineHeight = fontSize, letterSpacing = (-.05).em),
        ),
    )
}

@Composable
fun ScreenTitle(text: String) =
    DotText(text, 28.dp, Modifier.fillMaxWidth().semantics { heading() }, TextAlign.Center)

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(LocalPalette.current.card)
        .padding(horizontal = 16.dp, vertical = 20.dp),
    content = content,
)

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, main: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier.heightIn(min = 56.dp).alpha(if (enabled) 1f else .35f).clip(CircleShape)
            .background(if (main) palette.ink else palette.raised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (main) palette.card else palette.ink, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
) { Text(text, color = LocalPalette.current.muted) }

/** Three to a row. However many parts there are, the last row is always filled. */
@Composable
fun PartChips(parts: List<Part>, chosen: Set<Part>, enabled: Boolean = true, onToggle: (Part) -> Unit) {
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { part ->
                    val on = part in chosen
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                            .background(if (on) palette.raised else Color.Transparent)
                            .border(1.dp, if (on) palette.raised else palette.line, CircleShape)
                            .toggleable(on, enabled, Role.Checkbox) { onToggle(part) }
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).background(if (on) palette.red else palette.dotOff, CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(part.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Two or more choices in one pill, one of them chosen. */
@Composable
fun <T> Switcher(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    val palette = LocalPalette.current
    Row(Modifier.clip(CircleShape).background(palette.raised).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == chosen
            Box(
                Modifier.heightIn(min = 42.dp).clip(CircleShape).background(if (on) palette.ink else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, fontSize = 14.sp, color = if (on) palette.card else palette.muted) }
        }
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardOptions,
    onDone: () -> Unit,
    fills: ContentType? = null,
    hint: String? = null,
) {
    val palette = LocalPalette.current
    val secret = keyboard.keyboardType == KeyboardType.Password
    var shown by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(label, Modifier.padding(start = 20.dp, bottom = 6.dp), color = palette.muted, fontSize = 14.sp)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (fills != null) contentType = fills
            },
            singleLine = true,
            textStyle = LocalTextStyle.current,
            cursorBrush = SolidColor(palette.red),
            keyboardOptions = keyboard,
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
        ) { input ->
            Row(
                Modifier.heightIn(min = 56.dp).clip(CircleShape).background(palette.card).border(1.dp, palette.line, CircleShape)
                    .padding(start = 20.dp, end = if (secret) 6.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { input() }
                if (secret) LinkButton(if (shown) "Hide" else "Show") { shown = !shown }
            }
        }
        if (hint != null) Text(hint, Modifier.padding(start = 20.dp, top = 6.dp), color = palette.muted, fontSize = 14.sp)
    }
}

/** Line icons on a 24-unit grid. */
object Icons {
    const val PREVIOUS = "M14.5 6l-6 6 6 6"
    const val NEXT = "M9.5 6l6 6-6 6"
    const val FILTER = "M5 8h14M8 12.5h8M10.5 17h3"
}

@Composable
fun LineIcon(path: String, color: Color, modifier: Modifier = Modifier) {
    val shape = androidx.compose.runtime.remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(20.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(shape, color, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun RoundButton(icon: String, label: String, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier.size(48.dp).alpha(if (enabled) 1f else .35f).clip(CircleShape)
            .background(if (active) palette.ink else palette.raised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { LineIcon(icon, if (active) palette.card else palette.ink) }
}

/** Stand-in profile picture. Each number is how many dots a row has to the right of the centre line, itself included. */
private val Person = listOf(0, 0, 0, 2, 3, 3, 3, 2, 0, 4, 5, 6, 6, 0, 0)

@Composable
fun Avatar(size: Dp, background: Color) {
    val ink = LocalPalette.current.ink
    Canvas(Modifier.size(size).clip(CircleShape).background(background)) {
        val step = this.size.width / Person.size
        Person.forEachIndexed { y, half ->
            for (x in 1 - half until half) drawCircle(ink, step * .38f, Offset((7.5f + x) * step, (y + .5f) * step))
        }
    }
}
