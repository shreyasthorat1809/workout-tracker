package io.github.shreyasthorat1809.workoutlog

import java.time.LocalDate
import java.time.YearMonth

/** Saved by [key], shared with the web app and checked by the database, so keys must never change. */
enum class Part(val key: Char, val label: String) {
    CHEST('c', "Chest"),
    BACK('b', "Back"),
    SHOULDERS('s', "Shoulders"),
    BICEPS('i', "Biceps"),
    TRICEPS('t', "Triceps"),
    FOREARMS('f', "Forearms"),
    ABS('o', "Abs/Core"),
    GLUTES('g', "Glutes"),
    QUADS('q', "Quads"),
    HAMSTRINGS('h', "Hamstrings"),
    CALVES('v', "Calves"),
    CARDIO('r', "Cardio"),
    FULL_BODY('w', "Full Body"),
}

/** "ct" -> chest and triceps, always in the order of [Part]. Unknown letters are ignored. */
fun parseParts(keys: String?): Set<Part> =
    Part.entries.filter { it.key in keys.orEmpty() }.toSet()

fun Set<Part>.encode(): String =
    Part.entries.filter { it in this }.joinToString("") { it.key.toString() }

fun Set<Part>.names(): String =
    Part.entries.filter { it in this }.joinToString(" + ") { it.label }

/** Full Body replaces single muscles and the other way round. Cardio goes with either. */
fun Set<Part>.toggled(part: Part): Set<Part> = when {
    part in this -> this - part
    part == Part.FULL_BODY -> filter { it == Part.CARDIO }.toSet() + part
    part == Part.CARDIO -> this + part
    else -> this - Part.FULL_BODY + part
}

/** A full body day counts as training every muscle, but not as cardio. */
fun Set<Part>.trains(part: Part): Boolean =
    part in this || (part != Part.CARDIO && Part.FULL_BODY in this)

/** Days with nothing trained are never in the map, so its keys are exactly the workout days. */
typealias WorkoutLog = Map<LocalDate, Set<Part>>

fun WorkoutLog.with(day: LocalDate, parts: Set<Part>): WorkoutLog =
    if (parts.isEmpty()) this - day else this + (day to parts)

fun WorkoutLog.inMonth(month: YearMonth, filter: Part? = null): Int =
    count { (day, parts) -> YearMonth.from(day) == month && (filter == null || parts.trains(filter)) }

fun WorkoutLog.lastTrained(part: Part, today: LocalDate): LocalDate? =
    filter { (day, parts) -> !day.isAfter(today) && parts.trains(part) }.keys.maxOrNull()

data class Settings(
    val female: Boolean = false,
    val parts: Set<Part> = Part.entries.toSet(),
    val mondayFirst: Boolean = true,
)
