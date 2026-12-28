package com.example.workouttracker

import androidx.compose.ui.graphics.Color
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Saved by [name], so renaming an entry loses its history. Labels and colors are safe to change. */
enum class BodyPart(val label: String, val color: Color) {
    CHEST("Chest", Color(0xFFF26B5E)),
    BACK("Back", Color(0xFF4C9BE8)),
    SHOULDERS("Shoulders", Color(0xFFF2A33A)),
    BICEPS("Biceps", Color(0xFFA583F0)),
    TRICEPS("Triceps", Color(0xFFE878B5)),
    LEGS("Legs", Color(0xFF35B58A)),
    CORE("Core", Color(0xFFDDBB1F)),
    CARDIO("Cardio", Color(0xFF3DBDD0)),
}

/** Days with nothing trained are never in the map, so its keys are exactly the workout days. */
typealias WorkoutLog = Map<LocalDate, Set<BodyPart>>

fun WorkoutLog.toggled(date: LocalDate, part: BodyPart): WorkoutLog {
    val current = this[date].orEmpty()
    val updated = if (part in current) current - part else current + part
    return if (updated.isEmpty()) this - date else this + (date to updated)
}

fun WorkoutLog.workoutsInWeek(day: LocalDate, firstDay: DayOfWeek): Int {
    val start = day.with(TemporalAdjusters.previousOrSame(firstDay))
    return (0L..6L).count { start.plusDays(it) in this }
}

fun WorkoutLog.workoutsInMonth(month: YearMonth): Int = keys.count { YearMonth.from(it) == month }

/** Consecutive weeks with a workout. A week still in progress can extend the streak, not break it. */
fun WorkoutLog.weekStreak(today: LocalDate, firstDay: DayOfWeek): Int {
    var week = if (workoutsInWeek(today, firstDay) > 0) today else today.minusWeeks(1)
    var streak = 0
    while (workoutsInWeek(week, firstDay) > 0) {
        streak++
        week = week.minusWeeks(1)
    }
    return streak
}

fun WorkoutLog.lastTrained(part: BodyPart): LocalDate? =
    filterValues { part in it }.keys.maxOrNull()
