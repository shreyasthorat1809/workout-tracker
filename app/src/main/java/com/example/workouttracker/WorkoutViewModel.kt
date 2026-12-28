package com.example.workouttracker

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.time.LocalDate

class WorkoutViewModel(application: Application) : AndroidViewModel(application) {
    private val store = WorkoutStore(application)

    var log by mutableStateOf(store.load())
        private set

    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set

    /** The app can sit in the background past midnight. */
    fun refreshToday() {
        today = LocalDate.now()
    }

    fun toggle(date: LocalDate, part: BodyPart) {
        log = log.toggled(date, part)
        store.save(date, log[date].orEmpty())
    }
}
