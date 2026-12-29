package io.github.shreyasthorat1809.workoutlog

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {
    private fun many(hour: Int) = (0 until 2000).map { pickGreeting(hour, null, Random(it)) }.toSet()

    @Test fun `greetings fit the time of day`() {
        val clues = mapOf("Good morning" to 5..11, "Good afternoon" to 12..16, "Good evening" to 17..21)
        for (hour in 0..23) {
            val lines = many(hour)
            for ((words, hours) in clues) assertEquals("$words at $hour", hour in hours, lines.any { it.startsWith(words) })
            assertEquals("late at $hour", hour >= 22 || hour < 5, lines.any { it.startsWith("Night owl") })
            assertTrue("Welcome back%!" in lines)
        }
    }

    @Test fun `never the same greeting twice in a row`() {
        var last: String? = null
        repeat(3000) { val next = pickGreeting(23, last, Random(it)); assertFalse(next == last); last = next }
    }

    @Test fun `works with and without a name`() {
        assertEquals("Good morning, Sam\u2014let's go.", addressed("Good morning%\u2014let's go.", " Sam Smith "))
        assertEquals("Welcome back!", addressed("Welcome back%!", ""))
        for (hour in listOf(8, 14, 19, 23)) many(hour).forEach { assertEquals(it, 1, it.count { c -> c == '%' }) }
    }
}
