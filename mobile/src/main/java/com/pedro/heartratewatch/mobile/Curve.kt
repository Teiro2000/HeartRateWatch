package com.pedro.heartratewatch.mobile

/** The user's own left or right. */
enum class Side(val word: String, val label: String) {
    LEFT("left", "Left"),
    RIGHT("right", "Right");

    val other: Side get() = if (this == LEFT) RIGHT else LEFT
}

/**
 * Which way the spine bulges (the convex side), in the upper and the lower back; null where there is
 * no curve or it isn't known. The sunken (concave) side is the opposite one.
 */
data class Curve(val upper: Side? = null, val lower: Side? = null) {
    val isSet: Boolean get() = upper != null || lower != null

    /** The one side everything bulges to, or null when there is no curve or it goes both ways (an S shape). */
    val single: Side? get() = listOfNotNull(upper, lower).distinct().singleOrNull()

    /** "Upper back bulges right, lower back bulges left." */
    fun describe(): String {
        if (!isSet) return "No curve entered."
        fun part(side: Side?) = side?.let { "bulges ${it.word}" } ?: "has no curve entered"
        return "Upper back ${part(upper)}, lower back ${part(lower)}."
    }
}

/** An exercise the user added themselves, usually one a physiotherapist gave them. */
data class OwnExercise(
    val id: String,
    val name: String,
    val how: String,
    val sides: OwnSides,
    /** Seconds, or a number of breaths when [byBreaths]. */
    val amount: Int,
    val byBreaths: Boolean
)

enum class OwnSides(val label: String) {
    NONE("No side"),
    LEFT("Left"),
    RIGHT("Right"),
    EACH("Each side")
}

/** The two halves of a breath. */
enum class Breath { IN, OUT }

/** One stretch of a running timer. */
data class TimerPhase(
    val title: String,
    val seconds: Int,
    /** What to do during it. */
    val cue: String = "",
    val breath: Breath? = null,
    /** "Breath 2 of 8", during breathing. */
    val count: String = ""
)

/**
 * The part of the daily routine that follows the user's curve, after the idea behind scoliosis-specific
 * therapy such as the Schroth method: breathe into the sunken side, gently work the prominent side.
 * It only follows the sides it is told; it doesn't diagnose a curve or check form.
 */
object CurveWork {

    const val BREATHS = 8
    const val INHALE_SECONDS = 4
    const val EXHALE_SECONDS = 6
    const val GET_READY_SECONDS = 5

    const val BREATHING_ID = "curve_breathing"

    /** Where to send the breath in: the sunken side of each curve. */
    fun inhaleCue(curve: Curve): String {
        if (!curve.isSet) return "Into both sides of your ribs, front, sides and back"
        val places = listOfNotNull(
            curve.upper?.let { "your ${it.other.word} upper ribs" },
            curve.lower?.let { "the ${it.other.word} side of your lower back" }
        )
        return "Into " + places.joinToString(" and ")
    }

    /** What to hold gently on the way out: the prominent side of each curve. */
    fun exhaleCue(curve: Curve): String {
        if (!curve.isSet) return "Gently brace your stomach and back evenly"
        val places = listOfNotNull(
            curve.upper?.let { "your ${it.word} upper side" },
            curve.lower?.let { "the ${it.word} side of your lower back" }
        )
        return "Gently brace " + places.joinToString(" and ")
    }

    fun breathing(curve: Curve): Stretch = Stretch(
        id = BREATHING_ID,
        name = if (curve.isSet) "Rotational breathing" else "Wide rib breathing",
        area = StretchArea.BREATHING,
        seconds = BREATHS * (INHALE_SECONDS + EXHALE_SECONDS),
        perSide = false,
        how = "Sit or stand tall. Breathe in through your nose: ${inhaleCue(curve).replaceFirstChar { it.lowercase() }}, " +
            "without lifting your shoulders. Breathe out slowly: ${exhaleCue(curve).replaceFirstChar { it.lowercase() }}, " +
            "keeping your height. Stop if you feel dizzy.",
        breaths = BREATHS,
        inhaleCue = inhaleCue(curve),
        exhaleCue = exhaleCue(curve)
    )

    /** Gentle strengthening for the prominent side; none until a curve is entered. */
    fun moves(curve: Curve): List<Stretch> = buildList {
        curve.upper?.let { side ->
            add(
                Stretch(
                    "curve_upper_press", "Rib press, ${side.word} side", StretchArea.CURVE, 45, false,
                    "Sit tall with your ${side.word} hand flat against your ${side.word} ribs. As you breathe out, gently " +
                        "press your ribs into your hand without leaning or twisting. Hold five seconds, relax, repeat."
                )
            )
        }
        curve.lower?.let { side ->
            add(
                Stretch(
                    "curve_lower_press", "Lower back press, ${side.word} side", StretchArea.CURVE, 45, false,
                    "Sit tall with your ${side.word} hand against the ${side.word} side of your lower back. As you breathe out, " +
                        "gently press that side into your hand without leaning or twisting. Hold five seconds, relax, repeat."
                )
            )
        }
        // A side plank works the whole side that's down, so it's only offered when one side is the prominent one.
        curve.single?.let { side ->
            add(
                Stretch(
                    "curve_side_plank", "Side plank, ${side.word} side down", StretchArea.CURVE, 20, false,
                    "Lie on your ${side.word} side, propped on your ${side.word} forearm, knees bent. Lift your hips until you " +
                        "are straight from knees to shoulders. Hold while breathing, and stop if your form goes."
                )
            )
        }
    }

    fun asStretch(own: OwnExercise): Stretch {
        val side = when (own.sides) {
            OwnSides.LEFT -> " (left side)"
            OwnSides.RIGHT -> " (right side)"
            else -> ""
        }
        return Stretch(
            id = own.id,
            name = own.name + side,
            area = StretchArea.OWN,
            seconds = if (own.byBreaths) own.amount * (INHALE_SECONDS + EXHALE_SECONDS) else own.amount,
            perSide = own.sides == OwnSides.EACH,
            how = own.how,
            breaths = if (own.byBreaths) own.amount else 0
        )
    }

    /** The whole of a day's routine: breathing first, then the curve work, the user's own, and the general stretches. */
    fun routine(curve: Curve, own: List<OwnExercise>, general: List<Stretch>): List<Stretch> =
        listOf(breathing(curve)) + moves(curve) + own.map(::asStretch) + general

    /** What a move's timer goes through, in order. */
    fun phases(stretch: Stretch): List<TimerPhase> = buildList {
        add(TimerPhase("Get ready", GET_READY_SECONDS))
        val sides = if (stretch.perSide) listOf("Left side", "Right side") else listOf("")
        sides.forEachIndexed { index, side ->
            if (index > 0) add(TimerPhase("Switch sides", GET_READY_SECONDS))
            if (stretch.breaths > 0) {
                for (breath in 1..stretch.breaths) {
                    val of = "$breath of ${stretch.breaths}"
                    val count = if (side.isEmpty()) "Breath $of" else "$side, breath $of"
                    add(TimerPhase("Breathe in", INHALE_SECONDS, stretch.inhaleCue, Breath.IN, count))
                    add(TimerPhase("Breathe out", EXHALE_SECONDS, stretch.exhaleCue, Breath.OUT, count))
                }
            } else {
                add(TimerPhase(side.ifEmpty { "Go" }, stretch.seconds))
            }
        }
    }
}
