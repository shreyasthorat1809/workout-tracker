package io.github.shreyasthorat1809.workoutlog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val card = RoundedCornerShape(28.dp)

/** Gender, name, then body parts, for a new account. */
@Composable
fun SetupFlow(name: String, onName: (String) -> Unit, onFinish: (Settings) -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    var female by rememberSaveable { mutableStateOf<Boolean?>(null) }
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    when (step) {
        0 -> GenderPage(female, { female = it }) { step = 1 }
        1 -> NamePage("What's your name?", name, "Continue") { onName(it); step = 2 }
        else -> PartsPage(emptySet(), "Start") { onFinish(Settings(female = female == true, parts = it)) }
    }
}

@Composable
fun GenderPage(female: Boolean?, onChoose: (Boolean) -> Unit, onDone: () -> Unit) = CentredPage {
    val palette = LocalPalette.current
    ScreenTitle("Choose your gender")
    PageText("It sets the body figure you see. You can change it later in settings.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(false to "Male", true to "Female").forEach { (value, label) ->
            val on = female == value
            Column(
                Modifier.weight(1f).clip(card).background(palette.card)
                    .border(2.dp, if (on) palette.red else Color.Transparent, card)
                    .selectable(on, role = Role.RadioButton) { onChoose(value) }
                    .padding(horizontal = 12.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BodyFigure(value, back = false, lit = emptySet(), Modifier.widthIn(max = 180.dp).fillMaxWidth())
                Text(label, Modifier.padding(top = 16.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    PillButton("Continue", Modifier.fillMaxWidth(), enabled = female != null, onClick = onDone)
}

@Composable
fun NamePage(title: String, name: String, button: String, onDone: (String) -> Unit) = CentredPage {
    var text by rememberSaveable { mutableStateOf(name) }
    val ready = text.isNotBlank()
    ScreenTitle(title)
    PageText("You can change it later in your profile.")
    Field(
        "Name", text, { text = it.take(40) },
        KeyboardOptions(KeyboardCapitalization.Words, false, KeyboardType.Text, ImeAction.Done),
        onDone = { if (ready) onDone(text.trim()) },
        fills = ContentType.PersonFullName,
    )
    PillButton(button, Modifier.fillMaxWidth(), enabled = ready) { onDone(text.trim()) }
}

@Composable
fun PartsPage(start: Set<Part>, button: String, onDone: (Set<Part>) -> Unit) = CentredPage {
    var chosen by rememberSaveable { mutableStateOf(start.encode()) }
    val parts = parseParts(chosen)
    ScreenTitle("What do you want to train?")
    PageText("Pick the body parts to show on your dashboard. You can change them later in settings.")
    PartChips(Part.entries, parts) { chosen = (if (it in parts) parts - it else parts + it).encode() }
    Spacer(Modifier.height(16.dp))
    PillButton(button, Modifier.fillMaxWidth(), enabled = parts.isNotEmpty()) { onDone(parts) }
}
