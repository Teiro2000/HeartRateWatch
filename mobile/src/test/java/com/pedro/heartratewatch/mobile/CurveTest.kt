package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CurveTest {

    private val sShape = Curve(upper = Side.RIGHT, lower = Side.LEFT)

    @Test
    fun theBreathGoesIntoTheSunkenSideAndTheProminentSideBraces() {
        assertEquals("Into your left upper ribs and the right side of your lower back", CurveWork.inhaleCue(sShape))
        assertEquals("Gently brace your right upper side and the left side of your lower back", CurveWork.exhaleCue(sShape))
        assertEquals("Into your right upper ribs", CurveWork.inhaleCue(Curve(upper = Side.LEFT)))
        assertEquals("Gently brace your left upper side", CurveWork.exhaleCue(Curve(upper = Side.LEFT)))
    }

    @Test
    fun withNoCurveTheBreathingIsEvenAndThereAreNoSideMoves() {
        val none = Curve()
        assertTrue("both sides" in CurveWork.inhaleCue(none))
        assertTrue("evenly" in CurveWork.exhaleCue(none))
        assertEquals("Wide rib breathing", CurveWork.breathing(none).name)
        assertTrue(CurveWork.moves(none).isEmpty())
    }

    @Test
    fun strengtheningIsOnTheProminentSideAndSidePlankOnlyForOneDirection() {
        assertEquals(
            listOf("Rib press, right side", "Lower back press, left side"),
            CurveWork.moves(sShape).map { it.name }
        )
        assertEquals(
            listOf("Lower back press, left side", "Side plank, left side down"),
            CurveWork.moves(Curve(lower = Side.LEFT)).map { it.name }
        )
        assertEquals("Side plank, right side down", CurveWork.moves(Curve(Side.RIGHT, Side.RIGHT)).last().name)
    }

    @Test
    fun theDrawingBendsTowardsTheEnteredSides() {
        assertTrue(spineOffset(sShape, 0.3f) > 0f)      // upper bulges right
        assertTrue(spineOffset(sShape, 0.82f) < 0f)     // lower bulges left
        assertEquals(0f, spineOffset(sShape, 0f), 1e-6f)
        assertEquals(0f, spineOffset(sShape, 1f), 1e-6f)
        assertEquals(0f, spineOffset(Curve(), 0.3f), 1e-6f)
    }

    @Test
    fun theRoutineStartsWithBreathingThenCurveWorkThenYourOwn() {
        val own = OwnExercise("own_1", "Door hang", "As shown", OwnSides.LEFT, 6, byBreaths = true)
        val general = Stretches.pickRoutine(random = Random(3), withCurve = true)
        val routine = CurveWork.routine(sShape, listOf(own), general)
        assertEquals(
            listOf(StretchArea.BREATHING, StretchArea.CURVE, StretchArea.CURVE, StretchArea.OWN),
            routine.take(4).map { it.area }
        )
        assertEquals("Door hang (left side)", routine[3].name)
        assertEquals(60, routine[3].seconds)
        assertEquals(routine.size, routine.map { it.id }.toSet().size)
    }

    @Test
    fun withACurveThereAreAFewGeneralStretchesAndNoneForOneSideOfTheTrunk() {
        val random = Random(11)
        var previous = emptyList<String>()
        repeat(500) {
            val routine = Stretches.pickRoutine(previous, random, withCurve = true)
            assertEquals(Stretches.GENERAL_WITH_CURVE, routine.map { it.area }.distinct().size)
            assertTrue(routine.all { it.area.general && it.area != StretchArea.SIDES && it.id != "side_plank" })
            assertTrue(routine.none { it.id in previous })
            previous = routine.map { it.id }
        }
    }

    @Test
    fun theBreathingTimerAlternatesForEveryBreath() {
        val phases = CurveWork.phases(CurveWork.breathing(sShape))
        assertEquals(1 + CurveWork.BREATHS * 2, phases.size)
        assertEquals("Get ready", phases[0].title)
        assertEquals(Breath.IN, phases[1].breath)
        assertEquals(CurveWork.inhaleCue(sShape), phases[1].cue)
        assertEquals(Breath.OUT, phases[2].breath)
        assertEquals("Breath 8 of 8", phases.last().count)
    }

    @Test
    fun otherTimersRunEachSideInTurn() {
        val both = Stretches.byId("thread_needle")!!
        assertEquals(listOf("Get ready", "Left side", "Switch sides", "Right side"), CurveWork.phases(both).map { it.title })
        val once = Stretches.byId("cat_cow")!!
        assertEquals(listOf("Get ready", "Go"), CurveWork.phases(once).map { it.title })
        val breaths = CurveWork.asStretch(OwnExercise("own_2", "Side breathing", "", OwnSides.EACH, 2, byBreaths = true))
        assertEquals(1 + 4 + 1 + 4, CurveWork.phases(breaths).size)
        assertEquals("Right side, breath 2 of 2", CurveWork.phases(breaths).last().count)
    }
}
