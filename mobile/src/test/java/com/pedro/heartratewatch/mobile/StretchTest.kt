package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class StretchTest {

    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun aRoutineHasOneMoveForEachAreaAndNeverRepeatsTheDayBefore() {
        assertEquals(Stretches.ALL.size, Stretches.ALL.map { it.id }.toSet().size)
        val random = Random(7)
        var previous = emptyList<String>()
        repeat(500) {
            val routine = Stretches.pickRoutine(previous, random)
            assertEquals(StretchArea.entries.toList(), routine.map { it.area })
            assertTrue(routine.none { it.id in previous })
            previous = routine.map { it.id }
        }
    }

    @Test
    fun everyMoveHasAVideoLink() {
        Stretches.ALL.forEach {
            assertTrue(it.id, Regex("[A-Za-z0-9_-]{11}").matches(it.videoId))
            assertEquals("https://www.youtube.com/watch?v=${it.videoId}", it.videoUrl)
        }
    }

    @Test
    fun everyMoveComesUpSoonerOrLater() {
        val random = Random(1)
        val seen = (1..300).flatMap { Stretches.pickRoutine(emptyList(), random) }.map { it.id }.toSet()
        assertEquals(Stretches.ALL.map { it.id }.toSet(), seen)
    }

    @Test
    fun theStreakCountsDaysInARow() {
        val done = setOf(day("2026-10-08"), day("2026-10-09"), day("2026-10-10"))
        assertEquals(3, Stretches.streakDays(done, day("2026-10-10")))
        // Today's can still be done.
        assertEquals(3, Stretches.streakDays(done, day("2026-10-11")))
        assertEquals(0, Stretches.streakDays(done, day("2026-10-12")))
        assertEquals(1, Stretches.streakDays(done + day("2026-10-12"), day("2026-10-12")))
        assertEquals(0, Stretches.streakDays(emptySet(), day("2026-10-12")))
    }

    @Test
    fun theTimerGetsYouReadyThenRunsTheMoveOnEachSide() {
        fun stretch(perSide: Boolean) = Stretch("x", "X", StretchArea.CORE, 30, perSide, "")
        assertEquals(listOf("Get ready", "Go"), StretchTimer.phases(stretch(false)).map { it.title })
        val both = StretchTimer.phases(stretch(true))
        assertEquals(listOf("Get ready", "Left side", "Switch sides", "Right side"), both.map { it.title })
        assertEquals(listOf(5, 30, 5, 30), both.map { it.seconds })
    }

    @Test
    fun theReminderIsNextDueTodayOrTomorrow() {
        val config = StretchReminderConfig(hour = 18, minute = 30)
        fun at(text: String) = LocalDateTime.parse(text)
        assertEquals(at("2026-10-09T18:30"), StretchReminder.nextTime(config, at("2026-10-09T07:00")))
        assertEquals(at("2026-10-10T18:30"), StretchReminder.nextTime(config, at("2026-10-09T18:30")))
    }
}
