package io.github.shreyasthorat1809.workoutlog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private class FigurePaths(data: FigureData) {
    val outline = path(data.outline)
    val head = path(data.head)
    val hair = path(data.hair)
    val tail = data.tail.takeIf { it.isNotEmpty() }?.let(::path)
    val hands = data.hands
    val muscles = data.muscles.map { (key, shape) -> key to path(shape) }
    val heart = path(HEART_PATH)
}

@Composable
fun BodyFigure(female: Boolean, back: Boolean, lit: Set<Part>, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val figure = remember(female, back) {
        FigurePaths(if (female) (if (back) femaleBack else femaleFront) else (if (back) maleBack else maleFront))
    }
    fun isLit(key: Char) = lit.any { it.key == key } || (Part.FULL_BODY in lit && key != 'x')
    Canvas(modifier.aspectRatio(216f / 400f)) {
        withTransform({
            scale(size.width / 216f, size.width / 216f, Offset.Zero)
            translate(108f, 0f)
        }) {
            if (!back) figure.tail?.let { drawPath(it, palette.hair) }
            mirrored {
                figure.hands.forEach {
                    drawLine(palette.skin, Offset(it.x1, it.y1), Offset(it.x2, it.y2), it.width, StrokeCap.Round)
                }
            }
            drawPath(figure.outline, palette.skin)
            clipPath(figure.outline) {
                mirrored {
                    figure.muscles.forEach { (key, shape) ->
                        drawPath(shape, if (isLit(key)) palette.red else palette.muscle)
                        drawPath(shape, palette.skin, style = Stroke(1.2f))
                    }
                }
            }
            drawPath(figure.outline, palette.skin, style = Stroke(2f))
            drawPath(figure.head, palette.face)
            drawPath(figure.hair, palette.hair)
            if (back) figure.tail?.let {
                drawPath(it, palette.hair)
                drawPath(it, palette.face, style = Stroke(1f))
            }
            if (!back && Part.CARDIO in lit) withTransform({
                translate(8f, 99f)
                scale(1.35f, 1.35f, Offset.Zero)
            }) {
                drawPath(figure.heart, palette.red)
                drawPath(figure.heart, Color.White, style = Stroke(1.4f))
            }
        }
    }
}

private fun DrawScope.mirrored(draw: DrawScope.() -> Unit) {
    draw()
    scale(-1f, 1f, Offset.Zero) { draw() }
}

@Composable
fun BodyFigures(female: Boolean, lit: Set<Part>) {
    val description = "Body diagram, front and back. Highlighted: ${lit.names().ifEmpty { "nothing" }}"
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    ) {
        listOf(false to "Front", true to "Back").forEach { (back, label) ->
            Column(Modifier.weight(1f, fill = false).widthIn(max = 140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BodyFigure(female, back, lit, Modifier.fillMaxWidth())
                Text(label, Modifier.padding(top = 8.dp), color = LocalPalette.current.muted, fontSize = 14.sp)
            }
        }
    }
}
