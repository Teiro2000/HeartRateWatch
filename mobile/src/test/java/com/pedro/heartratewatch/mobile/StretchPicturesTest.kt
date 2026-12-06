package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StretchPicturesTest {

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
        Stretches.ALL.forEach { stretch ->
            val picture = StretchPictures.of(stretch)
            assertNotNull(stretch.id, picture)
            assertTrue(stretch.id, picture!!.frames.size in 1..2)
            picture.frames.flatMap { it.marks }.flatMap(::points).forEach {
                assertTrue("${stretch.id} $it", it.x in 0f..StretchPictures.WIDTH && it.y in 0f..StretchPictures.HEIGHT)
            }
        }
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
