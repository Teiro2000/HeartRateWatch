package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeeklyRecapTest {
    private val zone = ZoneId.of("UTC")
    private fun at(day: String, hour: Int = 12) = LocalDate.parse(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun workout(day: String, vararg sets: LoggedSet) = WorkoutLog(
        id = day, startedAtMillis = at(day), templateName = "x",
        exercises = listOf(ExerciseLog("e", "ex", "Ex", sets.toList()))
    )

    @Test
    fun mondayStartsTheWeek() {
        assertEquals(LocalDate.parse("2026-10-12"), WeeklyRecap.mondayOf(LocalDate.parse("2026-10-18")))
        assertEquals(LocalDate.parse("2026-10-12"), WeeklyRecap.mondayOf(LocalDate.parse("2026-10-12")))
    }

    @Test
    fun summarizesOnlyThatWeek() {
        val lifts = Array(3) { LoggedSet("$it", 100.0, 5) }
        val workouts = listOf(
            workout("2026-10-14", *lifts, LoggedSet("p", seconds = 60)),
            workout("2026-10-11", *lifts)
        )
        val records = listOf(
            RecordEvent(at("2026-10-14"), "Squat: new est. 1RM 250 lb"), RecordEvent(at("2026-10-20"), "later")
        )
        val week = WeeklyRecap.summarize(workouts, records, LocalDate.parse("2026-10-12"), zone)

        assertEquals(1, week.workouts)
        assertEquals(4, week.sets)
        assertEquals(1500.0, week.liftedLb, 0.1)
        assertEquals(60, week.holdSeconds)
        assertEquals(1, week.activeDays)                      // only the 14th is in the week
        assertEquals(listOf("Squat: new est. 1RM 250 lb"), week.records.map { it.text })
    }
}
