package io.github.shreyasthorat1809.workoutlog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

private fun format(day: LocalDate, pattern: String) = day.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

/** "December 28", with the year when it isn't this one. */
private fun dayName(day: LocalDate, today: LocalDate, weekday: Boolean = false) =
    format(day, (if (weekday) "EEEE, " else "") + "MMMM d" + if (day.year != today.year) ", yyyy" else "")

/** A small screen, or large text on a normal one. */
@Composable
private fun isTight(): Boolean = LocalConfiguration.current.run { screenWidthDp / fontScale < 300 }

@Composable
fun HomeScreen(
    account: Account,
    settings: Settings,
    today: LocalDate,
    syncProblem: String?,
    onSave: (LocalDate, Set<Part>) -> Unit,
    onProfile: () -> Unit,
    filter: Part?,
    onFilter: () -> Unit,
) {
    // Dates are kept as text so they survive the app being closed in the background. An empty
    // open day means today, so the card moves on by itself at midnight.
    var openText by rememberSaveable { mutableStateOf("") }
    var monthText by rememberSaveable { mutableStateOf("") }
    var editText by rememberSaveable { mutableStateOf("") }
    var pickedText by rememberSaveable { mutableStateOf("") }
    val openDay = if (openText.isEmpty()) today else LocalDate.parse(openText)
    val month = if (monthText.isEmpty()) YearMonth.from(today) else YearMonth.parse(monthText)
    val editing = editText == "$openDay"

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var cardHeight by remember { mutableIntStateOf(0) }
    var holdCalendar by remember { mutableStateOf(false) }

    BackHandler(editing) { editText = "" }

    Box(Modifier.fillMaxSize().background(LocalPalette.current.background).safeDrawingPadding(), Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(scroll).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.padding(start = 8.dp, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                DotText("Workout log", 26.dp, Modifier.weight(1f).semantics { heading() })
                Box(
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onProfile)
                        .semantics { contentDescription = "Profile and settings" },
                ) { Avatar(48.dp, LocalPalette.current.card) }
            }
            if (syncProblem != null) Text(
                if (account.hasUnsent) "$syncProblem. Changes are saved on this phone and will sync later." else "$syncProblem. Showing what was last saved.",
                Modifier.padding(horizontal = 8.dp).padding(bottom = 4.dp), color = LocalPalette.current.muted, fontSize = 14.sp,
            )

            DayCard(
                openDay, today, account.log[openDay].orEmpty(), settings, editing,
                picked = parseParts(pickedText),
                onPick = { pickedText = parseParts(pickedText).toggled(it).encode() },
                onEdit = { pickedText = account.log[openDay].orEmpty().encode(); editText = "$openDay" },
                onCancel = { editText = "" },
                onSave = { onSave(openDay, parseParts(pickedText)); editText = "" },
                onToday = { openText = ""; monthText = "" },
                // The card can change height when another day is opened. Keep the calendar still under the finger.
                modifier = Modifier.onSizeChanged { size ->
                    val change = size.height - cardHeight
                    if (holdCalendar && change != 0) scope.launch { scroll.scrollBy(change.toFloat()) }
                    holdCalendar = false
                    cardHeight = size.height
                },
            )
            MonthCard(
                month, openDay, today, account.log, settings.mondayFirst, filter,
                onMonth = { monthText = if (it == YearMonth.from(today)) "" else "$it" },
                onDay = { day ->
                    holdCalendar = editing
                    openText = if (day == today) "" else "$day"
                },
                onFilter = onFilter,
            )
            CountCard(account.log.inMonth(month), month, today)
            LastTrainedCard(account.log, settings.parts, today)
        }
    }
    // Moving to a day that never resizes the card must not leave the hold waiting for a later change.
    LaunchedEffect(openDay) { kotlinx.coroutines.delay(200); holdCalendar = false }
}

@Composable
private fun DayCard(
    day: LocalDate,
    today: LocalDate,
    logged: Set<Part>,
    settings: Settings,
    editing: Boolean,
    picked: Set<Part>,
    onPick: (Part) -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onToday: () -> Unit,
    modifier: Modifier,
) = Card(modifier) {
    val isToday = day == today
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        DotText("${day.dayOfMonth}", 72.dp, Modifier.clearAndSetSemantics {})
        Column {
            Text(if (isToday) "Today" else format(day, "EEEE"), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(dayName(day, today, weekday = isToday), color = LocalPalette.current.muted, fontSize = 15.sp)
        }
    }
    BodyFigures(settings.female, if (editing) picked else logged)
    if (editing) {
        Text("What did you train?", Modifier.padding(bottom = 12.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
        // A part already in the workout stays visible even when it is off the dashboard.
        PartChips(Part.entries.filter { it in settings.parts || it in logged }, picked, onToggle = onPick)
        val removing = picked.isEmpty() && logged.isNotEmpty()
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cancel", Modifier.weight(1f), main = false, onClick = onCancel)
            PillButton(if (removing) "Remove workout" else "Save workout", Modifier.weight(if (isTight()) 1.4f else 2f), enabled = removing || picked.isNotEmpty(), onClick = onSave)
        }
    } else {
        Text(
            logged.names().ifEmpty { if (isToday) "No workout yet" else "Rest day" },
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        )
        val verb = if (logged.isEmpty()) "Add" else "Edit"
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isToday) PillButton("Back to today", Modifier.weight(3f), main = false, onClick = onToday)
            PillButton(if (isToday) "$verb today's workout" else verb, Modifier.weight(1f), onClick = onEdit)
        }
    }
}

@Composable
private fun MonthCard(
    month: YearMonth,
    openDay: LocalDate,
    today: LocalDate,
    log: WorkoutLog,
    mondayFirst: Boolean,
    filter: Part?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    onFilter: () -> Unit,
) = Card {
    val palette = LocalPalette.current
    Row(Modifier.padding(start = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                format(month.atDay(1), if (isTight()) "MMM yyyy" else "MMMM yyyy"), Modifier.semantics { heading() },
                fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val days = log.inMonth(month, filter)
            Text(
                if (filter == null) "All workouts" else "${filter.label}: $days ${if (days == 1) "day" else "days"}",
                color = palette.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        RoundButton(Icons.FILTER, "Filter by body part" + filter?.let { ", showing ${it.label}" }.orEmpty(), active = filter != null, onClick = onFilter)
        RoundButton(Icons.PREVIOUS, "Previous month") { onMonth(month.minusMonths(1)) }
        RoundButton(Icons.NEXT, "Next month", enabled = month < YearMonth.from(today)) { onMonth(month.plusMonths(1)) }
    }
    val first = if (mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
    Row(Modifier.padding(bottom = 8.dp).clearAndSetSemantics {}) {
        repeat(7) {
            val name = first.plus(it.toLong()).name
            Text(name.take(1) + name.substring(1, 3).lowercase(), Modifier.weight(1f), color = palette.muted, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
    val blanks = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    (0 until blanks + month.lengthOfMonth()).chunked(7).forEach { week ->
        Row(Modifier.padding(bottom = 2.dp)) {
            repeat(7) { column ->
                val number = (week.getOrNull(column) ?: -1) - blanks + 1
                Box(Modifier.weight(1f), Alignment.Center) {
                    if (number in 1..month.lengthOfMonth()) {
                        val day = month.atDay(number)
                        DayButton(day, today, day == openDay, log[day].orEmpty(), filter) { onDay(day) }
                    }
                }
            }
        }
    }
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.raised).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(dayName(openDay, today, weekday = true), color = palette.muted, fontSize = 14.sp)
        Text(
            log[openDay].orEmpty().names().ifEmpty { if (openDay == today) "Not logged yet" else "Rest day" },
            fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun DayButton(day: LocalDate, today: LocalDate, open: Boolean, parts: Set<Part>, filter: Part?, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val done = parts.isNotEmpty() && (filter == null || parts.trains(filter))
    val later = day.isAfter(today)
    val fill = when {
        open && (filter == null || done) -> SelectedRed
        open -> palette.raised
        done -> palette.ink
        else -> Color.Transparent
    }
    val text = when {
        open && (filter == null || done) -> Color.White
        done -> palette.card
        open || day == today -> palette.ink
        later -> palette.muted.copy(alpha = .5f)
        else -> palette.muted
    }
    val spoken = listOfNotNull(format(day, "MMMM d"), "today".takeIf { day == today }, parts.names().ifEmpty { null }).joinToString(", ")
    Box(
        Modifier.widthIn(max = 54.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape)
            .selectable(open, enabled = !later, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(3.dp).background(fill, CircleShape)
            .border(2.dp, if (day == today) palette.red else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("${day.dayOfMonth}", Modifier.clearAndSetSemantics {}, color = text, fontWeight = if (done || open || day == today) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
private fun CountCard(count: Int, month: YearMonth, today: LocalDate) = Card {
    val noun = if (count == 1) "workout" else "workouts"
    val place = if (month == YearMonth.from(today)) "this month" else "in " + format(month.atDay(1), "MMMM")
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "$count $noun $place" },
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        DotText("$count", 72.dp)
        Text("$noun $place", color = LocalPalette.current.muted)
    }
}

@Composable
private fun LastTrainedCard(log: WorkoutLog, shown: Set<Part>, today: LocalDate) {
    val parts = (shown - Part.FULL_BODY).sortedBy { it.label }
    if (parts.isEmpty()) return
    Card {
        Text("Days since last trained", Modifier.padding(bottom = 12.dp).semantics { heading() }, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        parts.forEach { part ->
            val days = log.lastTrained(part, today)?.let { ChronoUnit.DAYS.between(it, today) }
            val spoken = part.label + ": " + when (days) { null -> "not trained yet"; 1L -> "1 day"; else -> "$days days" }
            HorizontalDivider(color = LocalPalette.current.line)
            Row(Modifier.heightIn(min = 44.dp).clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
                Text(part.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                DotText(days?.toString() ?: "-", 28.dp)
            }
        }
    }
}

/** Shown in a sheet from the calendar's filter button. */
@Composable
fun FilterMenu(parts: Set<Part>, chosen: Part?, onChoose: (Part?) -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    val palette = LocalPalette.current
    Text("Show days with", Modifier.padding(start = 4.dp, bottom = 6.dp), color = palette.muted, fontSize = 14.sp)
    (listOf<Part?>(null) + Part.entries.filter { it in parts }).chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { part ->
                val on = part == chosen
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (on) palette.ink else palette.raised)
                        .selectable(on, role = Role.RadioButton) { onChoose(part) }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(part?.label ?: "All", color = if (on) palette.card else palette.ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Shown in a sheet from the profile picture. */
@Composable
fun ProfileMenu(
    name: String,
    email: String,
    settings: Settings,
    dark: Boolean,
    problem: String,
    version: String,
    /** Null when this is the newest version. */
    onUpdate: (() -> Unit)?,
    onEditName: () -> Unit,
    onTheme: (Boolean) -> Unit,
    onSettings: (Settings) -> Unit,
    onEditParts: () -> Unit,
    onSignOut: () -> Unit,
) = Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
    val palette = LocalPalette.current
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(64.dp, palette.raised)
        Column {
            Text(name.ifEmpty { "Signed in as" }, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(email, color = palette.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    MenuRow("Edit profile", onEditName) { LineIcon(Icons.NEXT, palette.muted) }
    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 16.dp), color = palette.line)
    Text("Settings", color = palette.muted, fontSize = 14.sp)
    MenuRow("Theme") { Switcher(listOf(false to "Light", true to "Dark"), dark, onTheme) }
    MenuRow("Gender") { Switcher(listOf(false to "Male", true to "Female"), settings.female) { onSettings(settings.copy(female = it)) } }
    MenuRow("Week starts on") { Switcher(listOf(true to "Mon", false to "Sun"), settings.mondayFirst) { onSettings(settings.copy(mondayFirst = it)) } }
    MenuRow("Body parts", onEditParts) { LineIcon(Icons.NEXT, palette.muted) }
    MenuRow("Sign out", onSignOut) {}
    if (problem.isNotEmpty()) Text(problem, fontSize = 14.sp)
    MenuRow("Version $version", onUpdate) { if (onUpdate != null) Text("Update available", color = palette.muted, fontSize = 14.sp) }
}

@Composable
private fun MenuRow(label: String, onClick: (() -> Unit)? = null, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 54.dp)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f))
    end()
}
