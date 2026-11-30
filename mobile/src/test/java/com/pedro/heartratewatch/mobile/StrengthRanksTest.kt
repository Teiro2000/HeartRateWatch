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
    fun machineAndAccessoryLiftsHaveStandardsToo() {
        listOf(
            "Back Extensions" to "back_extension",
            "Chest Press" to "chest_press",
            "Chest Supported Dumbbell Row" to "chest_supported_row",
            "Dumbbell Skull Crusher" to "skull_crusher",
            "Reverse Lat Pulldown" to "lat_pulldown",
            "Seated Face Pulls" to "face_pull",
            "Standing Face Pulls" to "face_pull",
            "Single Leg Dumbbell Hip Thrust" to "single_leg_hip_thrust",
            "Situps" to "situp",
            "Sit-Ups" to "situp",
            "Standing Leg Curl" to "standing_leg_curl",
            "Lying Leg Curl" to "leg_curl",
            "Wide Pull Ups" to "chin_up"
        ).forEach { (name, id) -> assertEquals(name, id, StrengthRanks.ownStandard(Exercise("x", name))?.id) }
        // Each alias belongs to one standard only.
        val aliases = StrengthRanks.STANDARDS.flatMap { it.aliases }
        assertEquals(aliases.size, aliases.toSet().size)
        aliases.forEach { assertEquals(it, StrengthRanks.normalize(it)) }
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
        // The main lifts are logged without the 45 lb bar.
        val history = listOf(
            workout(
                builtIn("Squat") to set(255.0, 1),
                builtIn("Bench Press") to set(205.0, 1),
                builtIn("Deadlift") to set(355.0, 1),
                builtIn("Dumbbell Curl") to set(120.0, 1)
            )
        )
        val overall = StrengthRanks.overall(StrengthRanks.results(DEFAULT_EXERCISES, history, man))
        assertEquals(0.7 * 60 + 0.3 * 100, overall.score!!, 1e-9)
        assertFalse(overall.provisional)
    }

    @Test
    fun theRankIsProvisionalUntilAllThreeAreLogged() {
        val history = listOf(workout(builtIn("Squat") to set(255.0, 1)))
        val overall = StrengthRanks.overall(StrengthRanks.results(DEFAULT_EXERCISES, history, man))
        assertEquals(60.0, overall.score!!, 1e-9)
        assertTrue(overall.provisional)
        assertEquals(listOf("Bench Press", "Deadlift"), overall.missingMainLifts)
    }

    @Test
    fun theBestSetEverCountsAndTwoNamesForALiftCountOnce() {
        val bench = Exercise("mine", "Bench")
        val history = listOf(
            workout(builtIn("Bench Press") to set(105.0, 1)),
            workout(builtIn("Bench Press") to set(205.0, 1), bench to set(55.0, 1))
        )
        val results = StrengthRanks.results(DEFAULT_EXERCISES + bench, history, man)
        assertEquals(60.0, results.first { it.exercise.name == "Bench Press" }.score!!, 1e-9)
        assertEquals(60.0, StrengthRanks.overall(results).score!!, 1e-9)
    }

    @Test
    fun anExerciseComparedWithAMainLiftCountsAsAMinorOne() {
        val smith = Exercise("smith", "Smith Machine Squat")
        val profile = man.copy(compareTo = mapOf("smith" to "squat"))
        val history = listOf(workout(builtIn("Squat") to set(255.0, 1), smith to set(550.0, 1)))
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
