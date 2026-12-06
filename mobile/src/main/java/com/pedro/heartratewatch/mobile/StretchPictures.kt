package com.pedro.heartratewatch.mobile

/**
 * Simple figure drawings of each stretch, as plain shapes on a [WIDTH] by [HEIGHT] sheet (y grows
 * downwards). [StretchPictureView] paints them.
 */

internal data class Pt(val x: Float, val y: Float)

/** What a shape is, which decides its colour. */
internal enum class Ink {
    /** The near side of the body. */
    BODY,
    /** The arm or leg on the far side. */
    FAR,
    /** Floor, wall, towel. */
    PROP,
    /** An arrow showing the movement, or the breath going out. */
    MOVE,
    /** The breath coming in. */
    BREATH,
    /** Where to feel it. */
    GLOW
}

internal sealed interface Mark {
    val ink: Ink

    /** A line through [points], with an arrowhead on the last one when [arrow]. */
    data class Path(val points: List<Pt>, override val ink: Ink, val width: Float, val arrow: Boolean = false) : Mark

    data class Oval(val center: Pt, val rx: Float, val ry: Float, override val ink: Ink) : Mark

    /** An eye or the like, drawn in the page colour on top of the head. */
    data class Eye(val center: Pt, override val ink: Ink = Ink.BODY) : Mark
}

internal data class PictureFrame(val caption: String, val marks: List<Mark>)

/** One or two frames in order, and where they are seen from. */
internal data class StretchPicture(val view: String, val frames: List<PictureFrame>)

internal object StretchPictures {

    const val WIDTH = 100f
    const val HEIGHT = 75f

    private const val FLOOR = 65f
    private const val LIMB = 3.4f
    private const val TRUNK = 5.4f

    /** The drawing for [stretch]; null for the user's own exercises and for anything without one. */
    fun of(stretch: Stretch, curve: Curve = Curve()): StretchPicture? = when (stretch.id) {
        CurveWork.BREATHING_ID -> breathing
        "curve_upper_press" -> curve.upper?.let { ribPress(it, lower = false) }
        "curve_lower_press" -> curve.lower?.let { ribPress(it, lower = true) }
        "curve_side_plank" -> curve.single?.let(::sidePlankOn)
        else -> general[stretch.id]
    }

    // ---- drawing helpers ----

    private class Sketch {
        val marks = mutableListOf<Mark>()

        private fun points(xy: FloatArray): List<Pt> = List(xy.size / 2) { Pt(xy[it * 2], xy[it * 2 + 1]) }

        /** A smooth bend from the first point to the last, pulled towards the middle one. */
        private fun bent(xy: FloatArray): List<Pt> {
            val (a, c, b) = points(xy)
            return List(CURVE_STEPS + 1) {
                val t = it.toFloat() / CURVE_STEPS
                val u = 1 - t
                Pt(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
            }
        }

        /** An arm or leg: x, y pairs from where it joins the body to its end. */
        fun limb(vararg xy: Float) = marks.add(Mark.Path(points(xy), Ink.BODY, LIMB))

        fun far(vararg xy: Float) = marks.add(Mark.Path(points(xy), Ink.FAR, LIMB))

        fun trunk(vararg xy: Float) = marks.add(Mark.Path(points(xy), Ink.BODY, TRUNK))

        /** A rounded or arched back: start, pull, end. */
        fun curvedTrunk(vararg xy: Float) = marks.add(Mark.Path(bent(xy), Ink.BODY, TRUNK))

        fun curvedLimb(vararg xy: Float) = marks.add(Mark.Path(bent(xy), Ink.BODY, LIMB))

        fun outline(vararg xy: Float) = marks.add(Mark.Path(points(xy), Ink.BODY, 1.8f))

        fun head(x: Float, y: Float, r: Float = 5.5f) = marks.add(Mark.Oval(Pt(x, y), r, r, Ink.BODY))

        fun eyes(x1: Float, y1: Float, x2: Float, y2: Float) {
            marks.add(Mark.Eye(Pt(x1, y1)))
            marks.add(Mark.Eye(Pt(x2, y2)))
        }

        fun floor() = prop(2f, FLOOR + 2.5f, 98f, FLOOR + 2.5f)

        fun prop(vararg xy: Float, width: Float = 1.2f) = marks.add(Mark.Path(points(xy), Ink.PROP, width))

        fun roll(x: Float, y: Float, r: Float) = marks.add(Mark.Oval(Pt(x, y), r, r, Ink.PROP))

        fun glow(x: Float, y: Float, rx: Float = 7f, ry: Float = 7f) = marks.add(Mark.Oval(Pt(x, y), rx, ry, Ink.GLOW))

        fun arrow(vararg xy: Float, ink: Ink = Ink.MOVE) = marks.add(Mark.Path(points(xy), ink, 1.6f, arrow = true))

        fun curvedArrow(vararg xy: Float) = marks.add(Mark.Path(bent(xy), Ink.MOVE, 1.6f, arrow = true))
    }

    private const val CURVE_STEPS = 14

    private fun frame(caption: String, draw: Sketch.() -> Unit) = PictureFrame(caption, Sketch().apply(draw).marks)

    private fun picture(view: String, vararg frames: PictureFrame) = StretchPicture(view, frames.toList())

    private fun PictureFrame.mirrored(caption: String = this.caption) = PictureFrame(
        caption,
        marks.map { mark ->
            fun Pt.flip() = Pt(WIDTH - x, y)
            when (mark) {
                is Mark.Path -> mark.copy(points = mark.points.map { it.flip() })
                is Mark.Oval -> mark.copy(center = mark.center.flip())
                is Mark.Eye -> mark.copy(center = mark.center.flip())
            }
        }
    )

    // ---- poses used more than once ----

    /** On hands and knees, head to the left, flat back. */
    private fun Sketch.allFours() {
        far(36f, 40f, 37f, 64f)
        far(68f, 40f, 73f, 63f, 90f, 63f)
        trunk(32f, 40f, 66f, 40f)
        trunk(32f, 40f, 24f, 37f)
        head(21f, 36f)
        limb(32f, 40f, 31f, 64f)
        limb(66f, 40f, 66f, 64f, 83f, 64f)
    }

    /** Lying on the back, head to the left, knees bent, arms by the sides. */
    private fun Sketch.onBackKneesBent() {
        floor()
        far(50f, 61f, 63f, 47f, 71f, 63f)
        head(15f, 59f)
        trunk(23f, 61f, 48f, 62f)
        limb(48f, 62f, 59f, 46f, 66f, 64f)
        limb(25f, 62f, 36f, 64f, 46f, 64f)
    }

    private val sidePlankDown = frame("1. Set up") {
        floor()
        far(52f, 61f, 69f, 62f, 83f, 57f)
        trunk(27f, 52f, 52f, 61f)
        head(20f, 46f)
        limb(52f, 61f, 69f, 64f, 84f, 60f)
        limb(27f, 52f, 27f, 64f, 40f, 64f)
        limb(27f, 52f, 39f, 44f, 49f, 58f)
    }

    private val sidePlankUp = frame("2. Lift your hips") {
        floor()
        far(50f, 55f, 69f, 61f, 83f, 57f)
        trunk(27f, 48f, 50f, 55f)
        head(19f, 43f)
        limb(50f, 55f, 69f, 64f, 84f, 60f)
        limb(27f, 48f, 27f, 64f, 40f, 64f)
        limb(27f, 48f, 39f, 39f, 49f, 52f)
        arrow(57f, 48f, 57f, 35f)
    }

    // ---- the curve work ----

    private val breathing: StretchPicture = run {
        fun Sketch.sitter(halfWidth: Float) {
            prop(24f, 66f, 76f, 66f)
            trunk(50f, 25f, 50f, 29f)
            head(50f, 19f, 7f)
            eyes(47.5f, 18f, 52.5f, 18f)
            outline(
                43f, 29f, 37f, 31f, 50f - halfWidth, 41f, 42f, 54f, 40f, 62f, 60f, 62f, 58f, 54f,
                50f + halfWidth, 41f, 63f, 31f, 57f, 29f
            )
            limb(37f, 31f, 24f, 44f, 50f - halfWidth - 1f, 43f)
            limb(63f, 31f, 76f, 44f, 50f + halfWidth + 1f, 43f)
        }
        picture(
            "From the front, hands on your ribs",
            frame("Breathe in: ribs widen") {
                sitter(15f)
                arrow(19f, 34f, 7f, 31f, ink = Ink.BREATH)
                arrow(81f, 34f, 93f, 31f, ink = Ink.BREATH)
            },
            frame("Breathe out: stay tall") {
                sitter(10f)
                arrow(7f, 31f, 19f, 34f)
                arrow(93f, 31f, 81f, 34f)
                arrow(50f, 10f, 50f, 1.5f)
            }
        )
    }

    /** Pressing the ribs (or lower back) on [side] into that hand, seen from behind. */
    private fun ribPress(side: Side, lower: Boolean): StretchPicture {
        fun Sketch.back() {
            prop(24f, 68f, 76f, 68f)
            trunk(50f, 17f, 50f, 22f)
            head(50f, 12f, 7f)
            outline(
                44f, 22f, 34f, 27f, 37f, 40f, 41f, 51f, 37f, 65f, 63f, 65f, 59f, 51f, 63f, 40f, 66f, 27f, 56f, 22f, 44f, 22f
            )
            far(50f, 24f, 50f, 63f)
            // The other arm rests.
            limb(66f, 27f, 73f, 45f, 72f, 61f)
        }
        // Drawn for the left (which is on the left, seen from behind) and mirrored for the right.
        val y = if (lower) 52f else 39f
        val x = if (lower) 43f else 40f
        val elbow = if (lower) 45f else 42f
        val place = if (lower) "lower back" else "ribs"
        val frames = listOf(
            frame("1. ${side.label} hand on your $place") {
                back()
                limb(34f, 27f, 21f, elbow, x, y)
                glow(x, y)
            },
            frame("2. Breathe out, press into it") {
                back()
                limb(34f, 27f, 21f, elbow, x, y)
                glow(x, y)
                arrow(57f, y, 47f, y)
            }
        )
        return StretchPicture(
            "From behind, so your left is on the left",
            if (side == Side.LEFT) frames else frames.map { it.mirrored() }
        )
    }

    /** The side plank with [side] on the floor, seen by someone facing you: your left is on their right. */
    private fun sidePlankOn(side: Side): StretchPicture {
        val frames = listOf(sidePlankDown to 20f, sidePlankUp to 19f).map { (frame, headX) ->
            val headY = if (headX == 20f) 46f else 43f
            val faced = frame.copy(marks = frame.marks + listOf(Mark.Eye(Pt(headX - 2f, headY - 1f)), Mark.Eye(Pt(headX + 2f, headY - 0.5f))))
            // As drawn the head is on the left, which puts the right side down.
            if (side == Side.RIGHT) faced else faced.mirrored()
        }
        return StretchPicture("From the front, ${side.word} side on the floor", frames)
    }

    // ---- the general stretches ----

    private val general: Map<String, StretchPicture> = mapOf(
        // Upper back mobility
        "cat_cow" to picture(
            "From the side",
            frame("1. Round your back up") {
                floor()
                far(36f, 40f, 37f, 64f)
                far(68f, 40f, 73f, 63f, 90f, 63f)
                curvedTrunk(32f, 40f, 49f, 14f, 66f, 40f)
                trunk(32f, 40f, 26f, 46f)
                head(22f, 50f)
                limb(32f, 40f, 31f, 64f)
                limb(66f, 40f, 66f, 64f, 83f, 64f)
                arrow(49f, 22f, 49f, 9f)
            },
            frame("2. Sink, lift your chest") {
                floor()
                far(36f, 40f, 37f, 64f)
                far(68f, 40f, 73f, 63f, 90f, 63f)
                curvedTrunk(32f, 40f, 49f, 60f, 66f, 40f)
                trunk(32f, 40f, 25f, 31f)
                head(22f, 27f)
                limb(32f, 40f, 31f, 64f)
                limb(66f, 40f, 66f, 64f, 83f, 64f)
                arrow(49f, 33f, 49f, 45f)
            }
        ),
        "thread_needle" to picture(
            "From the front",
            frame("1. Hands and knees") {
                floor()
                far(43f, 46f, 38f, 63f)
                far(57f, 46f, 62f, 63f)
                trunk(37f, 40f, 63f, 40f)
                head(50f, 30f, 7f)
                eyes(47.5f, 30f, 52.5f, 30f)
                limb(37f, 40f, 35f, 64f)
                limb(63f, 40f, 65f, 64f)
            },
            frame("2. Slide one arm under") {
                floor()
                far(52f, 44f, 47f, 63f)
                far(62f, 44f, 72f, 63f)
                trunk(40f, 57f, 63f, 40f)
                head(29f, 57f, 7f)
                eyes(27f, 55f, 28f, 60f)
                limb(63f, 40f, 78f, 50f, 70f, 64f)
                limb(40f, 57f, 62f, 63f, 90f, 63f)
                arrow(60f, 55f, 88f, 55f)
                glow(56f, 45f, 9f, 8f)
            }
        ),
        "open_book" to picture(
            "From above, lying on your side",
            frame("1. Arms together in front") {
                far(55f, 31f, 55f, 52f, 75f, 52f)
                far(33f, 31f, 33f, 63f)
                trunk(28f, 31f, 52f, 31f)
                head(18f, 31f)
                limb(52f, 31f, 51f, 55f, 72f, 56f)
                limb(28f, 31f, 28f, 65f)
            },
            frame("2. Open the top arm across") {
                far(55f, 31f, 55f, 52f, 75f, 52f)
                far(33f, 31f, 33f, 63f)
                trunk(28f, 31f, 52f, 31f)
                head(18f, 31f)
                limb(52f, 31f, 51f, 55f, 72f, 56f)
                limb(28f, 31f, 28f, 3f)
                curvedArrow(13f, 58f, -4f, 32f, 20f, 7f)
                glow(35f, 31f, 9f, 8f)
            }
        ),
        "towel_extension" to picture(
            "From the side",
            frame("Relax back over the towel") {
                floor()
                roll(31f, 60.5f, 5f)
                far(53f, 60f, 66f, 47f, 74f, 63f)
                head(15f, 58f)
                curvedTrunk(23f, 59f, 34f, 45f, 52f, 62f)
                limb(52f, 62f, 63f, 46f, 70f, 64f)
                limb(25f, 56f, 18f, 41f, 11f, 54f)
                arrow(17f, 28f, 17f, 37f)
                glow(31f, 53f, 8f, 6f)
            }
        ),
        "chin_tuck" to picture(
            "From the side",
            frame("1. Relaxed") {
                prop(40f, 5f, 40f, 72f, width = 0.8f)
                trunk(36f, 73f, 42f, 52f)
                trunk(42f, 52f, 57f, 36f)
                head(61f, 28f, 14f)
                limb(73f, 27f, 80f, 31f, 73f, 33f)
                eyes(68f, 24f, 68f, 24f)
            },
            frame("2. Draw your chin straight back") {
                prop(40f, 5f, 40f, 72f, width = 0.8f)
                trunk(36f, 73f, 40f, 52f)
                trunk(40f, 52f, 42f, 36f)
                head(44f, 27f, 14f)
                limb(56f, 26f, 63f, 30f, 56f, 32f)
                eyes(51f, 23f, 51f, 23f)
                arrow(88f, 38f, 68f, 38f)
            }
        ),

        // Chest and shoulders
        "doorway" to picture(
            "Front, then side",
            frame("1. Forearms on the frame") {
                prop(25f, 67f, 25f, 6f, 75f, 6f, 75f, 67f, width = 2f)
                trunk(41f, 29f, 59f, 29f)
                trunk(50f, 29f, 50f, 46f)
                head(50f, 19f)
                eyes(48f, 18.5f, 52f, 18.5f)
                limb(41f, 29f, 28f, 30f, 28f, 15f)
                limb(59f, 29f, 72f, 30f, 72f, 15f)
                limb(50f, 46f, 44f, 65f)
                limb(50f, 46f, 56f, 65f)
            },
            frame("2. Step through gently") {
                floor()
                prop(36.5f, 67f, 36.5f, 4f, width = 2.4f)
                far(50f, 47f, 43f, 56f, 32f, 63f)
                trunk(53f, 29f, 50f, 47f)
                head(58f, 19f)
                limb(50f, 47f, 65f, 51f, 64f, 64f)
                limb(53f, 29f, 39f, 29f, 38f, 15f)
                glow(55f, 32f)
                arrow(67f, 32f, 84f, 32f)
            }
        ),
        "wall_angels" to picture(
            "From the front, back against a wall",
            frame("1. Arms in a W") {
                floor()
                trunk(40f, 30f, 60f, 30f)
                trunk(50f, 30f, 50f, 47f)
                head(50f, 19f)
                eyes(48f, 18.5f, 52f, 18.5f)
                limb(50f, 47f, 43f, 65f)
                limb(50f, 47f, 57f, 65f)
                limb(40f, 30f, 28f, 39f, 27f, 24f)
                limb(60f, 30f, 72f, 39f, 73f, 24f)
                arrow(19f, 28f, 19f, 12f)
                arrow(81f, 28f, 81f, 12f)
            },
            frame("2. Slide up into a Y") {
                floor()
                trunk(40f, 30f, 60f, 30f)
                trunk(50f, 30f, 50f, 47f)
                head(50f, 19f)
                eyes(48f, 18.5f, 52f, 18.5f)
                limb(50f, 47f, 43f, 65f)
                limb(50f, 47f, 57f, 65f)
                limb(40f, 30f, 31f, 19f, 24f, 6f)
                limb(60f, 30f, 69f, 19f, 76f, 6f)
            }
        ),
        "clasped_opener" to picture(
            "From the side",
            frame("1. Clasp hands behind you") {
                floor()
                far(50f, 46f, 55f, 55f, 54f, 64f)
                trunk(50f, 27f, 50f, 46f)
                head(53f, 16f)
                limb(50f, 46f, 49f, 55f, 49f, 65f)
                limb(50f, 28f, 42f, 38f, 39f, 47f)
            },
            frame("2. Shoulders back, hands up") {
                floor()
                far(50f, 46f, 55f, 55f, 54f, 64f)
                curvedTrunk(49f, 27f, 54f, 36f, 50f, 46f)
                head(51f, 16f)
                limb(50f, 46f, 49f, 55f, 49f, 65f)
                limb(49f, 28f, 36f, 36f, 25f, 40f)
                arrow(20f, 45f, 17f, 29f)
                glow(55f, 32f)
            }
        ),
        "wall_chest" to picture(
            "From above",
            frame("1. Palm on the wall behind") {
                prop(12f, 6f, 12f, 70f, width = 2.4f)
                trunk(55f, 24f, 55f, 50f)
                limb(55f, 50f, 34f, 55f, 14f, 56f)
                head(55f, 37f, 8f)
                outline(62.5f, 34f, 68f, 37f, 62.5f, 40f)
            },
            frame("2. Turn your body away") {
                prop(12f, 6f, 12f, 70f, width = 2.4f)
                trunk(47f, 27f, 62f, 48f)
                limb(62f, 48f, 38f, 56f, 14f, 56f)
                head(54.5f, 37.5f, 8f)
                outline(59f, 31f, 65f, 30f, 62.5f, 35.5f)
                curvedArrow(83f, 50f, 91f, 24f, 69f, 12f)
                glow(60f, 47f)
            }
        ),
        "upper_trap" to picture(
            "From the front",
            frame("1. Sit tall") {
                trunk(27f, 52f, 73f, 52f)
                trunk(50f, 52f, 50f, 73f)
                trunk(50f, 52f, 50f, 36f)
                head(50f, 27f, 12f)
                eyes(45.5f, 25f, 54.5f, 25f)
                limb(27f, 52f, 22f, 73f)
                limb(73f, 52f, 78f, 73f)
            },
            frame("2. Ear towards shoulder") {
                trunk(27f, 52f, 73f, 52f)
                trunk(50f, 52f, 50f, 73f)
                curvedTrunk(50f, 52f, 50f, 40f, 39f, 36f)
                head(33f, 31f, 12f)
                eyes(32f, 25f, 26f, 32f)
                limb(27f, 52f, 22f, 73f)
                limb(73f, 52f, 78f, 73f)
                curvedArrow(55f, 9f, 34f, 4f, 20f, 20f)
                glow(60f, 45f, 9f, 6f)
            }
        ),

        // Back balance
        "bird_dog" to picture(
            "From the side",
            frame("1. Hands and knees") {
                floor()
                allFours()
            },
            frame("2. Opposite arm and leg long") {
                floor()
                far(32f, 40f, 31f, 64f)
                far(66f, 40f, 81f, 39f, 96f, 37f)
                trunk(32f, 40f, 66f, 40f)
                trunk(32f, 40f, 25f, 42f)
                head(22f, 43f)
                limb(32f, 39f, 18f, 34f, 4f, 32f)
                limb(66f, 40f, 66f, 63f, 83f, 63f)
                arrow(13f, 25f, 3f, 23f)
                arrow(85f, 30f, 96f, 28f)
            }
        ),
        "prone_y" to picture(
            "From above, then from the side",
            frame("1. Face down, arms in a Y") {
                trunk(41f, 31f, 59f, 31f)
                trunk(50f, 31f, 50f, 49f)
                head(50f, 22f)
                limb(50f, 49f, 45f, 72f)
                limb(50f, 49f, 55f, 72f)
                limb(41f, 31f, 32f, 19f, 24f, 6f)
                limb(59f, 31f, 68f, 19f, 76f, 6f)
            },
            frame("2. Lift your arms a little") {
                floor()
                far(62f, 62f, 94f, 63f)
                trunk(38f, 61f, 62f, 62f)
                head(31f, 56f)
                limb(62f, 62f, 78f, 64f, 94f, 64f)
                limb(39f, 59f, 25f, 54f, 10f, 51f)
                arrow(11f, 45f, 11f, 32f)
                glow(44f, 57f, 8f, 6f)
            }
        ),
        "scap_squeeze" to picture(
            "From behind",
            frame("1. Elbows by your sides") {
                trunk(34f, 33f, 66f, 33f)
                trunk(50f, 33f, 50f, 70f)
                head(50f, 18f, 8f)
                trunk(50f, 25f, 50f, 33f)
                limb(34f, 33f, 29f, 53f, 21f, 61f)
                limb(66f, 33f, 71f, 53f, 79f, 61f)
                glow(39f, 43f, 5f, 8f)
                glow(61f, 43f, 5f, 8f)
            },
            frame("2. Squeeze back and down") {
                trunk(36f, 34f, 64f, 34f)
                trunk(50f, 34f, 50f, 70f)
                head(50f, 18f, 8f)
                trunk(50f, 25f, 50f, 34f)
                limb(36f, 34f, 34f, 54f, 24f, 59f)
                limb(64f, 34f, 66f, 54f, 76f, 59f)
                glow(44.5f, 45f, 5f, 8f)
                glow(55.5f, 45f, 5f, 8f)
                arrow(28f, 25f, 43f, 29f)
                arrow(72f, 25f, 57f, 29f)
            }
        ),
        "prone_cobra" to picture(
            "From the side",
            frame("1. Face down, arms by sides") {
                floor()
                trunk(30f, 61f, 56f, 62f)
                head(22f, 59f)
                limb(56f, 62f, 74f, 64f, 93f, 64f)
                limb(31f, 60f, 43f, 64f, 55f, 64f)
            },
            frame("2. Lift your chest slightly") {
                floor()
                curvedTrunk(30f, 49f, 42f, 62f, 58f, 62f)
                trunk(30f, 49f, 25f, 47f)
                head(21f, 46f)
                limb(58f, 62f, 76f, 64f, 93f, 64f)
                limb(31f, 49f, 44f, 53f, 57f, 54f)
                arrow(11f, 54f, 11f, 38f)
                glow(36f, 53f, 8f, 7f)
            }
        ),
        "swimmers" to picture(
            "From the side",
            frame("1. One arm, opposite leg") {
                floor()
                far(39f, 61f, 24f, 63f, 9f, 63f)
                far(62f, 61f, 78f, 54f, 94f, 47f)
                trunk(38f, 61f, 62f, 62f)
                head(31f, 55f)
                limb(62f, 62f, 78f, 64f, 94f, 64f)
                limb(39f, 59f, 24f, 51f, 10f, 44f)
                arrow(8f, 38f, 8f, 27f)
                arrow(94f, 41f, 94f, 30f)
            },
            frame("2. Swap sides slowly") {
                floor()
                far(39f, 59f, 24f, 51f, 10f, 44f)
                far(62f, 61f, 78f, 63f, 94f, 63f)
                trunk(38f, 61f, 62f, 62f)
                head(31f, 55f)
                limb(62f, 62f, 78f, 55f, 94f, 48f)
                limb(39f, 61f, 24f, 64f, 9f, 64f)
            }
        ),

        // Core stability
        "dead_bug" to picture(
            "From the side",
            frame("1. Arms up, knees over hips") {
                floor()
                far(32f, 60f, 33f, 36f)
                far(53f, 61f, 54f, 44f, 70f, 44f)
                head(19f, 59f)
                trunk(27f, 62f, 50f, 62f)
                limb(29f, 61f, 28f, 37f)
                limb(50f, 62f, 50f, 45f, 66f, 45f)
            },
            frame("2. Lower opposite arm and leg") {
                floor()
                far(32f, 60f, 33f, 36f)
                far(53f, 61f, 69f, 57f, 85f, 54f)
                head(25f, 59f)
                trunk(33f, 62f, 54f, 62f)
                limb(35f, 59f, 20f, 50f, 5f, 49f)
                limb(54f, 62f, 54f, 45f, 70f, 45f)
                arrow(13f, 33f, 6f, 43f)
                arrow(89f, 40f, 89f, 50f)
            }
        ),
        "side_plank" to picture("From the front", sidePlankDown, sidePlankUp),
        "glute_bridge" to picture(
            "From the side",
            frame("1. Knees bent") { onBackKneesBent() },
            frame("2. Squeeze and lift your hips") {
                floor()
                far(46f, 50f, 66f, 45f, 71f, 63f)
                head(15f, 59f)
                trunk(23f, 61f, 44f, 52f)
                limb(44f, 52f, 61f, 44f, 65f, 64f)
                limb(25f, 62f, 36f, 64f, 46f, 64f)
                arrow(42f, 44f, 42f, 31f)
                glow(46f, 55f)
            }
        ),
        "pelvic_tilt" to picture(
            "From the side",
            frame("1. Relaxed, small gap") {
                floor()
                far(50f, 61f, 63f, 47f, 71f, 63f)
                head(15f, 59f)
                curvedTrunk(23f, 61f, 37f, 52f, 48f, 62f)
                limb(48f, 62f, 59f, 46f, 66f, 64f)
                limb(25f, 62f, 36f, 64f, 46f, 64f)
            },
            frame("2. Press your lower back down") {
                onBackKneesBent()
                arrow(37f, 43f, 37f, 55f)
                glow(37f, 61f, 9f, 5f)
            }
        ),
        "front_plank_easy" to picture(
            "From the side",
            frame("On your knees") {
                floor()
                trunk(30f, 51f, 50f, 57f)
                head(21f, 47f)
                limb(50f, 57f, 66f, 64f, 80f, 53f)
                limb(30f, 51f, 29f, 64f, 16f, 64f)
                glow(41f, 55f, 8f, 6f)
            },
            frame("Or on your toes") {
                floor()
                trunk(30f, 51f, 52f, 55f)
                head(21f, 48f)
                limb(52f, 55f, 70f, 58f, 87f, 61f, 89f, 65f)
                limb(30f, 51f, 29f, 64f, 16f, 64f)
                glow(42f, 53f, 8f, 6f)
            }
        ),

        // Sides of the trunk
        "child_side" to picture(
            "From above",
            frame("1. Sit back, reach forward") {
                far(46f, 63f, 38f, 50f, 40f, 68f)
                far(54f, 63f, 62f, 50f, 60f, 68f)
                trunk(50f, 62f, 50f, 39f)
                trunk(43f, 40f, 57f, 40f)
                head(50f, 30f, 6f)
                limb(43f, 40f, 42f, 22f, 43f, 5f)
                limb(57f, 40f, 58f, 22f, 57f, 5f)
            },
            frame("2. Walk both hands to one side") {
                far(46f, 63f, 38f, 50f, 40f, 68f)
                far(54f, 63f, 62f, 50f, 60f, 68f)
                curvedTrunk(50f, 62f, 49f, 48f, 61f, 41f)
                trunk(55f, 37f, 66f, 46f)
                head(68f, 34f, 6f)
                limb(55f, 37f, 64f, 22f, 78f, 11f)
                limb(66f, 46f, 79f, 33f, 90f, 21f)
                arrow(63f, 6f, 82f, 4f)
                glow(46f, 51f, 7f, 10f)
            }
        ),
        "standing_side" to picture(
            "From the front",
            frame("1. Reach one arm up") {
                floor()
                trunk(42f, 29f, 58f, 29f)
                trunk(50f, 29f, 50f, 46f)
                head(50f, 19f)
                eyes(48f, 18.5f, 52f, 18.5f)
                limb(50f, 46f, 43f, 65f)
                limb(50f, 46f, 57f, 65f)
                limb(42f, 29f, 38f, 40f, 39f, 50f)
                limb(58f, 29f, 60f, 16f, 59f, 3f)
            },
            frame("2. Lean away, don't twist") {
                floor()
                curvedTrunk(50f, 46f, 51f, 35f, 41f, 29f)
                trunk(35f, 33f, 48f, 25f)
                head(33f, 21f)
                eyes(30.5f, 21.5f, 34f, 19.5f)
                limb(50f, 46f, 43f, 65f)
                limb(50f, 46f, 57f, 65f)
                limb(35f, 33f, 33f, 43f, 36f, 52f)
                limb(48f, 25f, 40f, 12f, 24f, 8f)
                curvedArrow(66f, 15f, 55f, 2f, 38f, 2f)
                glow(55f, 36f, 6f, 9f)
            }
        ),
        "seated_side" to picture(
            "From the front, sitting cross-legged",
            frame("1. One hand on the floor") {
                floor()
                limb(50f, 56f, 30f, 62f, 56f, 65f)
                limb(50f, 56f, 70f, 62f, 44f, 65f)
                trunk(50f, 56f, 50f, 37f)
                trunk(43f, 37f, 57f, 37f)
                head(50f, 27f)
                eyes(48f, 26.5f, 52f, 26.5f)
                limb(43f, 37f, 31f, 49f, 24f, 64f)
                limb(57f, 37f, 62f, 24f, 60f, 10f)
            },
            frame("2. Arch the other arm over") {
                floor()
                limb(50f, 56f, 30f, 62f, 56f, 65f)
                limb(50f, 56f, 70f, 62f, 44f, 65f)
                curvedTrunk(50f, 56f, 51f, 45f, 40f, 40f)
                trunk(35f, 45f, 46f, 36f)
                head(31f, 33f)
                eyes(28.5f, 34f, 32f, 31.5f)
                limb(35f, 45f, 21f, 50f, 18f, 64f)
                curvedLimb(46f, 36f, 47f, 14f, 18f, 17f)
                curvedArrow(66f, 24f, 59f, 6f, 38f, 8f)
                glow(55f, 46f, 6f, 9f)
            }
        ),
        "banana" to picture(
            "From above, lying on your back",
            frame("1. Lie long, arms overhead") {
                trunk(50f, 27f, 50f, 48f)
                trunk(43f, 28f, 57f, 28f)
                head(50f, 20f)
                limb(43f, 28f, 43f, 4f)
                limb(57f, 28f, 57f, 4f)
                limb(50f, 48f, 45f, 72f)
                limb(50f, 48f, 55f, 72f)
            },
            frame("2. Walk hands and feet over") {
                curvedTrunk(54f, 27f, 41f, 38f, 53f, 50f)
                trunk(48f, 23f, 59f, 32f)
                head(58f, 20f)
                limb(48f, 23f, 56f, 12f, 68f, 4f)
                limb(59f, 32f, 70f, 20f, 80f, 13f)
                limb(53f, 50f, 57f, 61f, 67f, 71f)
                limb(53f, 50f, 64f, 59f, 76f, 65f)
                arrow(72f, 3f, 89f, 3f)
                arrow(75f, 72f, 90f, 69f)
                glow(41f, 38f, 7f, 10f)
            }
        ),

        // Hips and legs
        "hip_flexor" to picture(
            "From the side",
            frame("1. Kneel on one knee") {
                floor()
                trunk(40f, 47f, 40f, 27f)
                head(41f, 17f)
                far(40f, 47f, 57f, 47f, 58f, 64f)
                limb(40f, 47f, 35f, 64f, 18f, 64f)
                limb(40f, 29f, 47f, 39f, 55f, 45f)
            },
            frame("2. Tuck hips, shift forward") {
                floor()
                trunk(48f, 49f, 48f, 29f)
                head(49f, 19f)
                far(48f, 49f, 65f, 49f, 60f, 64f)
                limb(48f, 49f, 35f, 64f, 18f, 64f)
                limb(48f, 31f, 55f, 41f, 63f, 47f)
                arrow(60f, 26f, 79f, 26f)
                glow(47f, 52f)
            }
        ),
        "hamstring" to picture(
            "From the side",
            frame("1. Towel round one foot") {
                floor()
                far(48f, 62f, 64f, 63f, 80f, 63f)
                head(15f, 59f)
                trunk(23f, 61f, 48f, 62f)
                limb(48f, 62f, 55f, 47f, 70f, 45f)
                limb(25f, 61f, 36f, 59f, 45f, 50f)
                prop(45f, 50f, 72f, 44f, width = 1.8f)
            },
            frame("2. Raise it, leg straight") {
                floor()
                far(48f, 62f, 64f, 63f, 80f, 63f)
                head(15f, 59f)
                trunk(23f, 61f, 48f, 62f)
                limb(48f, 62f, 55f, 47f, 62f, 33f)
                limb(25f, 61f, 35f, 54f, 42f, 45f)
                prop(42f, 45f, 63f, 31f, width = 1.8f)
                curvedArrow(77f, 50f, 79f, 36f, 70f, 28f)
                glow(55f, 50f, 6f, 9f)
            }
        ),
        "figure_four" to picture(
            "From the side",
            frame("1. Ankle over other knee") {
                floor()
                head(15f, 59f)
                trunk(23f, 61f, 48f, 62f)
                far(48f, 62f, 59f, 46f, 70f, 63f)
                limb(48f, 60f, 49f, 41f, 60f, 45f)
                limb(25f, 62f, 36f, 64f, 46f, 64f)
            },
            frame("2. Draw the bottom leg in") {
                floor()
                head(15f, 59f)
                trunk(23f, 61f, 48f, 62f)
                far(48f, 62f, 43f, 44f, 59f, 42f)
                limb(48f, 60f, 56f, 43f, 44f, 43f)
                limb(25f, 59f, 33f, 49f, 45f, 48f)
                curvedArrow(72f, 38f, 66f, 24f, 50f, 27f)
                glow(51f, 59f)
            }
        ),
        "knees_chest" to picture(
            "From the side",
            frame("1. Knees bent") { onBackKneesBent() },
            frame("2. Hug them in, rock gently") {
                floor()
                head(15f, 59f)
                trunk(23f, 61f, 47f, 62f)
                far(47f, 61f, 37f, 46f, 52f, 46f)
                limb(47f, 62f, 34f, 49f, 49f, 47f)
                limb(25f, 59f, 35f, 55f, 44f, 45f)
                curvedArrow(66f, 55f, 68f, 36f, 52f, 33f)
                glow(45f, 61f, 8f, 5f)
            }
        )
    )
}
