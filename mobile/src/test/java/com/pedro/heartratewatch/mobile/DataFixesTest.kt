package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DataFixesTest {

    private val utc = ZoneId.of("UTC")
    private fun at(day: String, hour: Int = 12) = LocalDate.parse(day).atTime(hour, 0).atZone(utc).toInstant().toEpochMilli()

    private fun log(id: String, name: String, vararg weights: Double?) =
        ExerciseLog(id, "ex_$id", name, weights.mapIndexed { i, w -> LoggedSet("s$i", w, 10) })

    private fun workout(day: String, vararg exercises: ExerciseLog, hour: Int = 12) =
        WorkoutLog("w$day$hour", at(day, hour), at(day, hour) + 3_600_000L, "Workout", exercises.toList())

    @Test
    fun theRemovedExercisesAreFoundHoweverTheyAreTyped() {
        listOf(
            "Standing Face Pulls", "standing face pull", "Chest Press", "Standing Calf Raise", "Wide Pull Ups", "Wide Pull-Ups",
            "Single Leg Dumbbell Hip Thrust", "  chest   press "
        ).forEach { assertTrue(it, DataFixes.isRemoved(it)) }
        listOf(
            "Seated Face Pulls", "Face Pull", "Incline Bench Press", "Machine Chest Press", "Seated Calf Raise", "Calf Raise",
            "Pull Ups", "Chin-Up", "Hip Thrust", "Single Leg Hip Thrust", "Dumbbell Curl"
        ).forEach { assertFalse(it, DataFixes.isRemoved(it)) }
    }

    @Test
    fun removingAnExerciseTakesItsSetsAndItsPlaceInTemplates() {
        val history = listOf(
            workout("2026-03-01", log("a", "Chest Press", 100.0), log("b", "Seated Face Pulls", 30.0)),
            workout("2026-03-05", log("c", "Squat", 100.0))
        )
        val result = DataFixes.withoutExercisesLogged(history, setOf("ex_a"))
        assertEquals(listOf("Seated Face Pulls"), result[0].exercises.map { it.exerciseName })
        assertEquals(history[1], result[1])
        // also found by the name copied into the log, when the exercise id was already gone
        assertEquals(listOf("Seated Face Pulls"), DataFixes.withoutExercisesLogged(history, emptySet())[0].exercises.map { it.exerciseName })

        val templates = listOf(WorkoutTemplate("t", "Push", listOf("ex_a", "ex_x", "ex_y")))
        assertEquals(listOf("ex_x", "ex_y"), DataFixes.withoutExercises(templates, setOf("ex_a"))[0].exerciseIds)
    }

    @Test
    fun curlsUpToAndIncludingJune22AreHalvedAndNothingElseIs() {
        val history = listOf(
            workout("2026-06-21", log("a", "Dumbbell Curl", 60.0, 50.0, null), log("b", "Lat Pulldown", 100.0), hour = 23),
            workout("2026-06-22", log("c", "Dumbbell Curl", 60.0), hour = 0),
            workout("2026-06-22", log("g", "Dumbbell Curl", 60.0), hour = 23),
            workout("2026-06-23", log("h", "Dumbbell Curl", 60.0)),
            workout("2026-07-18", log("d", "Dumbbell Curl", 25.0)),
            workout("2025-01-14", log("e", "Dumbbell Curl", 15.0), log("f", "Leg Curl", 40.0))
        )
        val result = DataFixes.halveBothArmCurls(history, utc)
        assertEquals(listOf(30.0, 25.0, null), result[0].exercises[0].sets.map { it.weight })
        assertEquals(listOf(100.0), result[0].exercises[1].sets.map { it.weight })   // another exercise, same day
        assertEquals(listOf(30.0), result[1].exercises[0].sets.map { it.weight })    // all of 22 June is halved
        assertEquals(listOf(30.0), result[2].exercises[0].sets.map { it.weight })
        assertEquals(history[3], result[3])                                          // 23 June and later are left alone
        assertEquals(history[4], result[4])
        assertEquals(listOf(7.5), result[5].exercises[0].sets.map { it.weight })
        assertEquals(listOf(40.0), result[5].exercises[1].sets.map { it.weight })    // a leg curl is not a dumbbell curl
        // reps and ids are untouched
        assertEquals(history[0].exercises[0].sets.map { it.reps }, result[0].exercises[0].sets.map { it.reps })
        assertEquals(history[0].exercises[0].sets.map { it.id }, result[0].exercises[0].sets.map { it.id })
    }

    @Test
    fun theCutoffIsTheEndOfJune22InTheGivenZone() {
        val curl = log("a", "Dumbbell Curl", 40.0)
        val lastMoment = WorkoutLog("w1", at("2026-06-23", 0) - 1, null, "x", listOf(curl))
        val atMidnight = WorkoutLog("w2", at("2026-06-23", 0), null, "x", listOf(curl))
        val result = DataFixes.halveBothArmCurls(listOf(lastMoment, atMidnight), utc)
        assertEquals(20.0, result[0].exercises[0].sets[0].weight!!, 0.0)
        assertEquals(40.0, result[1].exercises[0].sets[0].weight!!, 0.0)
    }
}
