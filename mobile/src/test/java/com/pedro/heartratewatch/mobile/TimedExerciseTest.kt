package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class TimedExerciseTest {

    private fun planks(id: String, at: Long, vararg seconds: Int) = WorkoutLog(
        id = id, startedAtMillis = at, templateName = "Core",
        exercises = listOf(
            ExerciseLog(
                "l$id", "builtin_plank", "Plank", seconds.mapIndexed { i, s -> LoggedSet("$id-$i", seconds = s) }, timed = true
            )
        )
    )

    @Test
    fun plankIsBuiltInAndTimed() {
        assertTrue(DEFAULT_EXERCISES.single { it.name == "Plank" }.timed)
        assertTrue(looksTimed("side plank"))
        assertFalse(looksTimed("Squat"))
    }

    @Test
    fun anOlderExerciseListGetsOnePlank() {
        val old = listOf(Exercise("a", "Squat"))
        assertEquals(listOf("Squat", "Plank"), withPlank(old).map { it.name })
        val own = listOf(Exercise("b", "plank"))
        assertEquals(listOf(Exercise("b", "plank", timed = true)), withPlank(own))
    }

    @Test
    fun timesShowAsMinutesAndSeconds() {
        assertEquals("Plank 2*1:00 1*1:15", WorkoutText.exerciseLine(planks("w", 0, 60, 60, 75).exercises[0], WeightUnit.LB))
        assertEquals("2x0:45", WorkoutText.summarize(planks("w", 0, 45, 45).exercises[0].sets, WeightUnit.LB))
    }

    @Test
    fun aTimedExerciseSurvivesExportAndImport() {
        val bytes = ByteArrayOutputStream().also { WorkoutExporter.write(listOf(planks("w", 1_700_000_000_000, 60, 75)), it) }
        val plan = WorkoutImporter.plan(ByteArrayInputStream(bytes.toByteArray()), emptyList())
        val log = plan.workouts.single().exercises.single()
        assertTrue(log.timed)
        assertEquals(listOf(60, 75), log.sets.map { it.seconds })
        assertEquals(listOf<Int?>(null, null), log.sets.map { it.reps })
        assertTrue(plan.newExercises.single().timed)
    }

    @Test
    fun aLongerHoldIsAPersonalBestButTheFirstIsOnlyABaseline() {
        val first = planks("a", 1, 60)
        val longer = planks("b", 2, 50, 90)
        assertTrue(workoutRecords(listOf(first), first, WeightUnit.LB).isEmpty())
        assertEquals(listOf("Plank: longest hold 1:30"), workoutRecords(listOf(first, longer), longer, WeightUnit.LB))
        assertTrue(workoutRecords(listOf(longer, planks("c", 3, 80)), planks("c", 3, 80), WeightUnit.LB).isEmpty())
    }

    @Test
    fun onlyLiftRecordsAreKept() {
        assertTrue(isLiftRecord("Squat: new est. 1RM 250 lb"))
        assertTrue(isLiftRecord("Squat: heaviest set 225 lb x 5"))
        assertTrue(isLiftRecord("Plank: longest hold 1:30"))
        assertFalse(isLiftRecord("Fastest 5 km: 24:10"))
        assertFalse(isLiftRecord("Longest run: 6.00 km"))
        assertFalse(isLiftRecord("First 1 km run"))
    }
}
