package com.example.workouttracker

import android.content.Context
import java.time.LocalDate

/** One preference per workout day: "2026-12-28" -> "CHEST,TRICEPS". */
class WorkoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("workouts", Context.MODE_PRIVATE)

    fun load(): WorkoutLog = buildMap {
        for ((key, value) in prefs.all) {
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            val names = (value as? String).orEmpty().split(",")
            val parts = BodyPart.entries.filter { it.name in names }.toSet()
            if (parts.isNotEmpty()) put(date, parts)
        }
    }

    fun save(date: LocalDate, parts: Set<BodyPart>) {
        prefs.edit().apply {
            if (parts.isEmpty()) remove(date.toString())
            else putString(date.toString(), parts.joinToString(",") { it.name })
        }.apply()
    }
}
