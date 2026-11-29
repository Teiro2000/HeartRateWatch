package com.pedro.heartratewatch.mobile

/** What an activity is called on screen (pickers, history, charts). */
fun ActivityType.displayName(): String = when (this) {
    ActivityType.RUN -> "Running"
    ActivityType.WALK -> "Walking"
    ActivityType.BIKE -> "Biking"
    ActivityType.STATIONARY_BIKE -> "Stationary bike"
}

/** The order activities are offered in. */
val ACTIVITY_ORDER = listOf(ActivityType.RUN, ActivityType.WALK, ActivityType.BIKE, ActivityType.STATIONARY_BIKE)
