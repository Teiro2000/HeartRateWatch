package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StretchPicturesTest {

    private val curves = listOf(null, Side.LEFT, Side.RIGHT).let { sides ->
        sides.flatMap { upper -> sides.map { lower -> Curve(upper, lower) } }
    }

    private fun points(mark: Mark): List<Pt> = when (mark) {
        is Mark.Path -> mark.points
        is Mark.Oval -> listOf(
            Pt(mark.center.x - mark.rx, mark.center.y - mark.ry),
            Pt(mark.center.x + mark.rx, mark.center.y + mark.ry)
        )
        is Mark.Eye -> listOf(mark.center)
    }

    @Test
    fun everyBuiltInMoveHasADrawingThatStaysOnTheSheet() {
        val moves = Stretches.ALL.map { it to Curve() } +
            curves.flatMap { curve -> (CurveWork.moves(curve) + CurveWork.breathing(curve)).map { it to curve } }
        moves.forEach { (stretch, curve) ->
            val picture = StretchPictures.of(stretch, curve)
            assertNotNull(stretch.id, picture)
            assertTrue(stretch.id, picture!!.frames.size in 1..2)
            picture.frames.flatMap { it.marks }.flatMap(::points).forEach {
                assertTrue("${stretch.id} $it", it.x in 0f..StretchPictures.WIDTH && it.y in 0f..StretchPictures.HEIGHT)
            }
        }
    }

    @Test
    fun yourOwnExercisesHaveNone() {
        val own = OwnExercise("own_1", "Mine", "", OwnSides.LEFT, 30, false)
        assertNull(StretchPictures.of(CurveWork.asStretch(own)))
    }

    /** Where the places to feel it are, across the sheet. */
    private fun glows(picture: StretchPicture) =
        picture.frames.flatMap { it.marks }.filterIsInstance<Mark.Oval>().filter { it.ink == Ink.GLOW }.map { it.center.x }

    @Test
    fun thePressIsDrawnOnTheSideEntered() {
        // Seen from behind, so left is on the left of the sheet.
        val curve = Curve(upper = Side.LEFT, lower = Side.RIGHT)
        val (upper, lower) = CurveWork.moves(curve)
        val left = glows(StretchPictures.of(upper, curve)!!)
        val right = glows(StretchPictures.of(lower, curve)!!)
        assertTrue(left.isNotEmpty() && left.all { it < StretchPictures.WIDTH / 2 })
        assertTrue(right.isNotEmpty() && right.all { it > StretchPictures.WIDTH / 2 })
    }

    @Test
    fun theSidePlankPutsTheEnteredSideOnTheFloor() {
        // Facing you, someone lying on their left side has their head on your right.
        fun headX(side: Side): Float {
            val curve = Curve(side, side)
            val plank = CurveWork.moves(curve).single { it.id == "curve_side_plank" }
            val picture = StretchPictures.of(plank, curve)!!
            assertEquals("From the front, ${side.word} side on the floor", picture.view)
            return picture.frames.first().marks.filterIsInstance<Mark.Eye>().first().center.x
        }
        assertTrue(headX(Side.LEFT) > StretchPictures.WIDTH / 2)
        assertTrue(headX(Side.RIGHT) < StretchPictures.WIDTH / 2)
    }

    @Test
    fun birdDogReachesWithOppositeLimbs() {
        val limbs = StretchPictures.of(Stretches.byId("bird_dog")!!)!!.frames[1].marks
            .filterIsInstance<Mark.Path>().filter { !it.arrow && it.ink != Ink.PROP }
        // The head is to the left, so the reaching arm ends far left and the reaching leg far right.
        val arm = limbs.single { it.points.last().x < 10f }
        val leg = limbs.single { it.points.last().x > 90f }
        // One on the near side of the body and one on the far side.
        assertEquals(setOf(Ink.BODY, Ink.FAR), setOf(arm.ink, leg.ink))
    }
}
