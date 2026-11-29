package com.pedro.heartratewatch.mobile

/** One completed cardio session, as saved in History. */
data class RunSummary(
    val startedAtMillis: Long,
    val durationSeconds: Int,
    val distanceMeters: Float,
    // Seconds per kilometer, or null if there is none (no distance was recorded).
    val avgPaceSecPerKm: Int? = null,
    // Fastest actual time (seconds) to cover each distance anywhere within the session, from a
    // sliding window over every distance sample recorded (see
    // PhoneSessionTracker.bestSplitSeconds) -- null if it never covered that far.
    val best1kmSeconds: Int? = null,
    val best5kmSeconds: Int? = null,
    val best10kmSeconds: Int? = null,
    val activityType: ActivityType = ActivityType.RUN,
    // Weight carried on a walk (rucking), in lb like every stored weight; entered afterwards in
    // History. 0 means none.
    val packWeightLb: Float = 0f,
    // Time spent stopped (red lights and the like) on an outdoor bike ride; left out of the average
    // speed. 0 for every other activity.
    val stoppedSeconds: Int = 0,
    // Whether this session met the distance target at the time. Set when it is saved and then kept
    // for good: changing the target later doesn't take a star away or hand one to older sessions.
    val reachedTarget: Boolean = false
)
