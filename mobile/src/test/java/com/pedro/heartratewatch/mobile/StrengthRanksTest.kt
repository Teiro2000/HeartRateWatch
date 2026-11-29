package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrengthRanksTest {

    private val man = Profile(Sex.MALE, 200.0)
    private fun builtIn(name: String) = DEFAULT_EXERCISES.first { it.name == name }

    private fun workout(vararg lifts: Pair<Exercise, LoggedSet>) = WorkoutLog(
        id = "w", startedAtMillis = 0, templateName = "T",
        exercises = lifts.mapIndexed { i, (e, set) -> ExerciseLog("l$i", e.id, e.name, listOf(set), timed = e.timed) }
    )

    private fun set(weight: Double? = null, reps: Int? = null, seconds: Int? = null) = LoggedSet("s", weight, reps, seconds)

    @Test
    fun everyBuiltInExerciseHasItsOwnStandard() {
        DEFAULT_EXERCISES.forEach { assertTrue(it.name, StrengthRanks.ownStandard(it) != null) }
        assertEquals(StrengthRanks.STANDARDS.size, StrengthRanks.STANDARDS.map { it.id }.toSet().size)
        StrengthRanks.STANDARDS.forEach { standard ->
            listOf(standard.male, standard.female).forEach { anchors ->
                assertEquals(standard.name, 5, anchors.size)
                assertEquals(standard.name, anchors.sorted().distinct(), anchors)
            }
        }
    }

    @Test
    fun namesMatchHoweverTheyWereTyped() {
        fun idFor(name: String, timed: Boolean = false) = StrengthRanks.ownStandard(Exercise("x", name, timed = timed))?.id
        assertEquals("dumbbell_curl", idFor("Dumbbell Suppinated Curl"))
        assertEquals("dumbbell_curl", idFor("DB Curls"))
        assertEquals("chin_up", idFor("Pull-Ups"))
        assertEquals("lat_pulldown", idFor("Lat Pull Down"))
        assertEquals("calf_raise", idFor("Seated Calf Raise"))
        // A different lift that merely contains a known name doesn't borrow its standard.
        assertNull(idFor("Hack Squat"))
        assertNull(idFor("Standing Leg Curl Machine"))
        // A time standard only fits a timed exercise, and the other way round.
        assertEquals("plank", idFor("Plank", timed = true))
        assertNull(idFor("Plank"))
        assertNull(idFor("Squat", timed = true))
    }

    @Test
    fun scoresFollowTheAnchorsAndInvert() {
        val anchors = listOf(0.75, 1.25, 1.5, 2.25, 2.75)
        assertEquals(0.0, StrengthRanks.score(0.0, anchors), 1e-9)
        anchors.forEachIndexed { i, a -> assertEquals(20.0 * (i + 1), StrengthRanks.score(a, anchors), 1e-9) }
        assertEquals(70.0, StrengthRanks.score(1.875, anchors), 1e-9)
        assertEquals(120.0, StrengthRanks.score(10.0, anchors), 1e-9)
        listOf(5.0, 20.0, 33.0, 60.0, 90.0, 100.0, 110.0).forEach {
            assertEquals(it, StrengthRanks.score(StrengthRanks.valueFor(it, anchors), anchors), 1e-9)
        }
    }

    @Test
    fun ranksStartAtTheirScore() {
        assertEquals("Rookie", StrengthRanks.rankFor(19.9).name)
        assertEquals("Bronze", StrengthRanks.rankFor(20.0).name)
        assertEquals("Gold", StrengthRanks.rankFor(69.9).name)
        assertEquals("Legend", StrengthRanks.rankFor(120.0).name)
        assertNull(StrengthRanks.nextRank(115.0))
    }

    @Test
    fun theWeightShownForARankEarnsIt() {
        for (standard in StrengthRanks.STANDARDS.filter { it.kind != LiftKind.TIME }) {
            for (rank in StrengthRanks.RANKS.drop(1)) {
                for (reps in listOf(1, 5, 12)) {
                    val weight = StrengthRanks.weightFor(rank, standard, man, reps)!!
                    val score = StrengthRanks.setScore(set(weight, reps), standard, man)
                    // Assisted by more than bodyweight isn't possible, so there's nothing to score there.
                    if (score != null) assertEquals("${standard.name} ${rank.name} x$reps", rank.name, StrengthRanks.rankFor(score).name)
                }
            }
        }
        val plank = StrengthRanks.standard("plank")!!
        assertEquals(90, StrengthRanks.secondsFor(StrengthRanks.RANKS.first { it.name == "Gold" }, plank, Sex.MALE))
    }

    @Test
    fun bodyweightCountsForChinUpsAndRepsAreCapped() {
        val chin = StrengthRanks.standard("chin_up")!!
        // No weight written down is bodyweight; assistance takes away from it.
        assertEquals(200.0 * (1 + 5 / 30.0), StrengthRanks.oneRepMaxLb(set(reps = 5), chin.kind, 200.0)!!, 1e-9)
        assertEquals(150.0, StrengthRanks.oneRepMaxLb(set(-50.0, 1), chin.kind, 200.0)!!, 1e-9)
        assertNull(StrengthRanks.oneRepMaxLb(set(reps = 5), LiftKind.WEIGHT, 200.0))
        assertEquals(
            StrengthRanks.oneRepMaxLb(set(100.0, 12), LiftKind.WEIGHT, 200.0)!!,
            StrengthRanks.oneRepMaxLb(set(100.0, 40), LiftKind.WEIGHT, 200.0)!!,
            1e-9
        )
    }

    @Test
    fun nothingIsRankedWithoutAProfile() {
        val history = listOf(workout(builtIn("Squat") to set(300.0, 1)))
        val results = StrengthRanks.results(DEFAULT_EXERCISES, history, Profile())
        assertNull(StrengthRanks.overall(results).score)
    }

    @Test
    fun theBigThreeAreSeventyPercentOfTheOverallRank() {
        // 200 lb man: each main lift exactly at "intermediate" (60), a curl exactly at "elite" (100).
        val history = listOf(
            workout(
                builtIn("Squat") to set(300.0, 1),
                builtIn("Bench Press") to set(250.0, 1),
                builtIn("Deadlift") to set(400.0, 1),
                builtIn("Dumbbell Curl") to set(120.0, 1)
            )
        )
        val overall = StrengthRanks.overall(StrengthRanks.results(DEFAULT_EXERCISES, history, man))
        assertEquals(0.7 * 60 + 0.3 * 100, overall.score!!, 1e-9)
        assertFalse(overall.provisional)
    }

    @Test
    fun theRankIsProvisionalUntilAllThreeAreLogged() {
        val history = listOf(workout(builtIn("Squat") to set(300.0, 1)))
        val overall = StrengthRanks.overall(StrengthRanks.results(DEFAULT_EXERCISES, history, man))
        assertEquals(60.0, overall.score!!, 1e-9)
        assertTrue(overall.provisional)
        assertEquals(listOf("Bench Press", "Deadlift"), overall.missingMainLifts)
    }

    @Test
    fun theBestSetEverCountsAndTwoNamesForALiftCountOnce() {
        val bench = Exercise("mine", "Bench")
        val history = listOf(
            workout(builtIn("Bench Press") to set(150.0, 1)),
            workout(builtIn("Bench Press") to set(250.0, 1), bench to set(100.0, 1))
        )
        val results = StrengthRanks.results(DEFAULT_EXERCISES + bench, history, man)
        assertEquals(60.0, results.first { it.exercise.name == "Bench Press" }.score!!, 1e-9)
        assertEquals(60.0, StrengthRanks.overall(results).score!!, 1e-9)
    }

    @Test
    fun anExerciseComparedWithAMainLiftCountsAsAMinorOne() {
        val smith = Exercise("smith", "Smith Machine Squat")
        val profile = man.copy(compareTo = mapOf("smith" to "squat"))
        val history = listOf(workout(builtIn("Squat") to set(300.0, 1), smith to set(550.0, 1)))
        val results = StrengthRanks.results(DEFAULT_EXERCISES + smith, history, profile)
        val compared = results.first { it.exercise.id == "smith" }
        assertTrue(compared.compared)
        assertFalse(compared.isMainLift)
        assertEquals(100.0, compared.score!!, 1e-9)
        assertEquals(0.7 * 60 + 0.3 * 100, StrengthRanks.overall(results).score!!, 1e-9)
    }

    @Test
    fun anExerciseCanBeLeftOutAndDeletedOnesStillCount() {
        val gone = Exercise("gone", "Leg Press")
        val history = listOf(workout(gone to set(550.0, 1), builtIn("Plank") to set(seconds = 90)))
        val results = StrengthRanks.results(
            listOf(builtIn("Plank")), history, man.copy(compareTo = mapOf("builtin_plank" to StrengthRanks.NOT_RANKED))
        )
        assertNull(results.first { it.exercise.id == "builtin_plank" }.score)
        assertEquals(60.0, results.first { it.exercise.id == "gone" }.score!!, 1e-9)
        // Squat, bench and deadlift are always listed, even if deleted.
        assertEquals(3, results.count { it.isMainLift })
    }
}
