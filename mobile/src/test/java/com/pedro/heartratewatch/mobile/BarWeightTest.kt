package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarWeightTest {

    private val bench = Exercise("bench", "Bench Press")
    private val profile = Profile(Sex.MALE, 200.0)

    private fun workout(exercise: Exercise, day: Long, vararg sets: Pair<Double?, Int>) = WorkoutLog(
        id = "w$day",
        startedAtMillis = day,
        templateName = "Workout",
        exercises = listOf(
            ExerciseLog(
                "l$day", exercise.id, exercise.name,
                sets.mapIndexed { i, (weight, reps) -> LoggedSet("s$day-$i", weight, reps) }
            )
        )
    )

    @Test
    fun onlySquatBenchInclineBenchAndDeadliftLeaveTheBarOut() {
        listOf("Squat", "Bench Press", "Deadlift", "back squats", "Incline Bench Press", "incline barbell bench press")
            .forEach { assertEquals(it, BAR_LB, barLb(it), 0.0) }
        listOf("Dumbbell Bench Press", "Incline Dumbbell Press", "Romanian Deadlift", "Front Squat", "Leg Press", "Dip")
            .forEach { assertEquals(it, 0.0, barLb(it), 0.0) }
    }

    @Test
    fun theBarCountsTowardsTheRankButTheBestSetStaysAsLogged() {
        val result = StrengthRanks.results(listOf(bench), listOf(workout(bench, 1, 105.0 to 1)), profile)
            .first { it.exercise == bench }
        assertEquals(40.0, result.score!!, 1e-6)       // 150 lb at 200 lb bodyweight: 0.75x, "novice"
        assertEquals(105.0, result.bestSet!!.weight!!, 0.0)
    }

    @Test
    fun theLoggedWeightIsShownWithTheTotalAfterIt() {
        assertEquals("110 lb (155 lb with bar) x 8", formatSet(LoggedSet("s", 110.0, 8), WeightUnit.LB, BAR_LB))
        assertEquals("110 lb x 8", formatSet(LoggedSet("s", 110.0, 8), WeightUnit.LB))
        assertEquals(
            "110lbs (155lbs with bar) 2x8",
            WorkoutText.summarize(List(2) { LoggedSet("$it", 110.0, 8) }, WeightUnit.LB, BAR_LB)
        )
    }

    @Test
    fun personalBestsAndVolumeIncludeTheBar() {
        val first = workout(bench, 1, 100.0 to 1)
        val second = workout(bench, 2, 110.0 to 1)
        assertEquals(
            listOf("Bench Press: new est. 1RM 155 lb with bar", "Bench Press: heaviest set 110 lb (155 lb with bar) x 1"),
            workoutRecords(listOf(first, second), second, WeightUnit.LB)
        )
        assertEquals(155.0, volumeLb(second.exercises[0]), 1e-6)
    }

    @Test
    fun anEmptyBarCountsButABlankWeightDoesNot() {
        val log = workout(bench, 1, 0.0 to 10, null to 10).exercises[0]
        assertEquals(450.0, volumeLb(log), 1e-6)
        assertEquals(1, buildPoints(listOf(workout(bench, 1, 0.0 to 10)), bench.id).size)
        assertNull(LoggedSet("s", null, 10).withBar(BAR_LB).weight)
    }

    @Test
    fun otherLiftsAreUnchanged() {
        val curl = Exercise("curl", "Dumbbell Curl")
        assertEquals(200.0, volumeLb(workout(curl, 1, 20.0 to 10, 0.0 to 10).exercises[0]), 1e-6)
        assertEquals(0, buildPoints(listOf(workout(curl, 1, 0.0 to 10)), curl.id).size)
    }
}
