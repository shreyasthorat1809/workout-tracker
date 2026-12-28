package io.github.shreyasthorat1809.workoutlog

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutsTest {
    private val today = LocalDate.of(2026, 12, 28)

    @Test fun `keys match the web app`() {
        assertEquals("cbsitfogqhvrw", Part.entries.toSet().encode())
        assertEquals("ct", parseParts("tc?").encode())
        assertEquals("Chest + Triceps", parseParts("tc").names())
    }

    @Test fun `full body replaces single muscles but not cardio`() {
        assertEquals("rw", parseParts("cbr").toggled(Part.FULL_BODY).encode())
        assertEquals("cr", parseParts("rw").toggled(Part.CHEST).encode())
        assertEquals("rw", parseParts("w").toggled(Part.CARDIO).encode())
        assertEquals("b", parseParts("cb").toggled(Part.CHEST).encode())
    }

    @Test fun `full body trains every muscle except cardio`() {
        assertTrue(parseParts("w").trains(Part.CALVES))
        assertFalse(parseParts("w").trains(Part.CARDIO))
    }

    @Test fun `counts and last trained`() {
        val log = mapOf(
            LocalDate.of(2025, 12, 31) to parseParts("q"),
            LocalDate.of(2026, 11, 30) to parseParts("w"),
            LocalDate.of(2026, 12, 28) to parseParts("cr"),
        )
        assertEquals(1, log.inMonth(YearMonth.of(2026, 12)))
        assertEquals(1, log.inMonth(YearMonth.of(2026, 11), Part.BACK))
        assertEquals(0, log.inMonth(YearMonth.of(2026, 11), Part.CARDIO))
        assertEquals(LocalDate.of(2026, 11, 30), log.lastTrained(Part.QUADS, today))
        assertNull(emptyMap<LocalDate, Set<Part>>().lastTrained(Part.CHEST, today))
        assertTrue(log.with(today, emptySet()).keys.none { it == today })
    }
}
