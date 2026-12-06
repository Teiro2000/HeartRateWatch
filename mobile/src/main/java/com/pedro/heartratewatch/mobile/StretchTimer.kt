package com.pedro.heartratewatch.mobile

/** One stretch of a running timer. */
data class TimerPhase(val title: String, val seconds: Int)

object StretchTimer {

    const val GET_READY_SECONDS = 5

    /** What a move's timer goes through, in order: a few seconds to get ready, then the move, once on each side when it has two. */
    fun phases(stretch: Stretch): List<TimerPhase> = buildList {
        add(TimerPhase("Get ready", GET_READY_SECONDS))
        if (stretch.perSide) {
            add(TimerPhase("Left side", stretch.seconds))
            add(TimerPhase("Switch sides", GET_READY_SECONDS))
            add(TimerPhase("Right side", stretch.seconds))
        } else {
            add(TimerPhase("Go", stretch.seconds))
        }
    }
}
