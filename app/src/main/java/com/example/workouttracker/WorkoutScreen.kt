package com.example.workouttracker

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

private val muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun WorkoutScreen(
    log: WorkoutLog,
    today: LocalDate,
    onToggle: (LocalDate, BodyPart) -> Unit,
) {
    // null means "today" / "this month", so both follow the date past midnight.
    var pickedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pickedMonth by rememberSaveable { mutableStateOf<YearMonth?>(null) }
    val selected = pickedDate ?: today
    val month = pickedMonth ?: YearMonth.from(today)
    val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Summary(log, today, firstDay)
            Spacer(Modifier.height(4.dp))
            Card {
                MonthCalendar(
                    log = log,
                    month = month,
                    today = today,
                    selected = selected,
                    firstDay = firstDay,
                    onSelect = { pickedDate = it.takeIf { date -> date != today } },
                    onMonth = { pickedMonth = it.takeIf { m -> m != YearMonth.from(today) } },
                    onBackToToday = {
                        pickedDate = null
                        pickedMonth = null
                    },
                )
            }
            Card {
                DayEditor(selected, today, log[selected].orEmpty()) { onToggle(selected, it) }
            }
            Card { LastTrained(log, today) }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        content = content,
    )
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun Summary(log: WorkoutLog, today: LocalDate, firstDay: DayOfWeek) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Stat(log.workoutsInWeek(today, firstDay), "This week", Modifier.weight(1f))
        Stat(log.workoutsInMonth(YearMonth.from(today)), "This month", Modifier.weight(1f))
        Stat(log.weekStreak(today, firstDay), "Week streak", Modifier.weight(1f))
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(
            "$value",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 40.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp,
        )
        Text(label, color = muted, fontSize = 14.sp)
    }
}

@Composable
private fun MonthCalendar(
    log: WorkoutLog,
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    firstDay: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    onMonth: (YearMonth) -> Unit,
    onBackToToday: () -> Unit,
) {
    val locale = Locale.getDefault()
    val canGoForward = month < YearMonth.from(today)
    // The gesture detector outlives recompositions, so it must read the latest month.
    val swipe by rememberUpdatedState { distance: Float ->
        if (distance > 0) onMonth(month.minusMonths(1))
        else if (canGoForward) onMonth(month.plusMonths(1))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        CardTitle(
            month.format(DateTimeFormatter.ofPattern("LLL yyyy", locale)),
            Modifier.weight(1f).padding(start = 4.dp),
        )
        if (canGoForward || selected != today) {
            TextButton(onClick = onBackToToday) { Text("Today") }
        }
        Chevron("Previous month", pointsLeft = true) { onMonth(month.minusMonths(1)) }
        Chevron("Next month", pointsLeft = false, enabled = canGoForward) {
            onMonth(month.plusMonths(1))
        }
    }
    Spacer(Modifier.height(8.dp))

    Column(
        Modifier.pointerInput(Unit) {
            var distance = 0f
            detectHorizontalDragGestures(
                onDragStart = { distance = 0f },
                onDragEnd = { if (kotlin.math.abs(distance) > 48.dp.toPx()) swipe(distance) },
            ) { change, amount ->
                change.consume()
                distance += amount
            }
        },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row {
            for (offset in 0L..6L) {
                Text(
                    firstDay.plus(offset).getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    Modifier.weight(1f).clearAndSetSemantics {},
                    color = muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val blanks = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
        val cells = List(blanks) { null } + (1..month.lengthOfMonth()).map(month::atDay)
        cells.chunked(7).forEach { week ->
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (column in 0..6) {
                    val date = week.getOrNull(column)
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(
                            date = date,
                            parts = log[date].orEmpty(),
                            isToday = date == today,
                            isSelected = date == selected,
                            enabled = date <= today,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    parts: Set<BodyPart>,
    isToday: Boolean,
    isSelected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val fill by animateColorAsState(
        if (parts.isEmpty()) colors.surfaceVariant.copy(alpha = 0f) else colors.surfaceVariant,
    )
    val spoken = buildString {
        append(date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())))
        if (isToday) append(", today")
        if (parts.isNotEmpty()) append(", trained ${parts.sorted().joinToString { it.label }}")
    }
    Column(
        modifier
            .heightIn(min = 48.dp)
            .fillMaxHeight()
            .clip(shape)
            .background(fill)
            .then(if (isSelected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                selected = isSelected
                if (enabled) onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${date.dayOfMonth}",
            color = when {
                !enabled -> muted.copy(alpha = 0.45f)
                isToday || parts.isNotEmpty() -> colors.onSurface
                else -> muted
            },
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            softWrap = false,
        )
        Spacer(Modifier.height(4.dp))
        // One strip per day, split evenly between everything trained.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(5.dp).clip(CircleShape)) {
            parts.sorted().forEach { Box(Modifier.weight(1f).height(5.dp).background(it.color)) }
        }
    }
}

@Composable
private fun Chevron(
    label: String,
    pointsLeft: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.25f)
    IconButton(onClick, Modifier.semantics { contentDescription = label }, enabled = enabled) {
        Canvas(Modifier.size(14.dp)) {
            val tip = size.width * if (pointsLeft) 0.25f else 0.75f
            val tail = size.width - tip
            val middle = Offset(tip, size.height / 2)
            drawLine(color, Offset(tail, 0f), middle, 2.dp.toPx(), StrokeCap.Round)
            drawLine(color, middle, Offset(tail, size.height), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun DayEditor(
    date: LocalDate,
    today: LocalDate,
    parts: Set<BodyPart>,
    onToggle: (BodyPart) -> Unit,
) {
    // Two columns would break "Shoulders" mid-word at large font sizes.
    val columns = if (LocalDensity.current.fontScale > 1.2f) 1 else 2
    Column(Modifier.padding(horizontal = 4.dp)) {
        CardTitle(
            when (date) {
                today -> "What did you train today?"
                else -> date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
            },
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyPart.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { part ->
                        PartChip(part, part in parts, Modifier.weight(1f)) { onToggle(part) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartChip(part: BodyPart, checked: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (checked) part.color else colors.surfaceVariant)
    val dot by animateColorAsState(if (checked) Ink else part.color)
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(fill)
            .toggleable(checked, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Dot(dot)
        Text(
            part.label,
            color = if (checked) Ink else colors.onSurface,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

@Composable
private fun LastTrained(log: WorkoutLog, today: LocalDate) {
    // Longest rest first, so the top row is what is due. Never-trained parts go last.
    val rows = BodyPart.entries
        .map { it to log.lastTrained(it) }
        .sortedWith(compareBy(nullsLast()) { it.second })

    Column(Modifier.padding(horizontal = 4.dp)) {
        CardTitle("Last trained")
        Spacer(Modifier.height(8.dp))
        rows.forEach { (part, date) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Dot(part.color)
                Text(
                    part.label,
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                )
                Text(
                    when (val days = date?.let { ChronoUnit.DAYS.between(it, today) }) {
                        null -> "Not yet"
                        0L -> "Today"
                        1L -> "Yesterday"
                        else -> "$days days ago"
                    },
                    color = muted,
                    fontSize = 15.sp,
                )
            }
        }
    }
}
