package com.pedro.heartratewatch.mobile

/** The sounds played during a cardio session. */
enum class AlertType { PACE_TOO_SLOW, PACE_TOO_FAST, TARGET_REACHED, HALFWAY }

/**
 * What kind of cardio a session is. A stationary bike session is only timed -- no GPS, pace, splits,
 * or distance alerts -- and its distance is typed in afterwards. WALK tracks like a run (and its
 * history entries can carry a rucking pack weight); BIKE is outdoor biking, which tracks GPS
 * distance but reports speed (km/h or mph) and leaves time spent stopped (red lights and the like)
 * out of it.
 */
enum class ActivityType {
    RUN, STATIONARY_BIKE, WALK, BIKE;

    /** Measures GPS distance (everything except the stationary bike). */
    val usesGps: Boolean get() = this != STATIONARY_BIKE

    /** Shown as speed (km/h, mph) rather than pace (min per km/mi). */
    val showsSpeed: Boolean get() = this == BIKE
}

data class TrainingSettings(
    val paceAlertsEnabled: Boolean = false,
    // Pace, in whole seconds per kilometer. A *lower* value is a *faster* pace. See
    // PhoneTrackingService.handlePace for how these map to alert types.
    val fastestPaceSecPerKm: Int = 240,
    val slowestPaceSecPerKm: Int = 420,
    // The "pace too slow" alert is held back for this many seconds after a session starts, since
    // everyone starts below their target effort before warming up. "Too fast" is never held back.
    val warmupSeconds: Int = 30,
    // After a "too fast" alert, no new pace alert plays for this long.
    val breakTimerSeconds: Int = 30,
    val distanceTargetMeters: Float? = null,
    // Display units -- govern the pace/distance readouts (Cardio menu, leaderboard, history, stats).
    // Values themselves always stay canonical (seconds per km, meters) everywhere else, including in
    // the alert checks and RunSummary -- these two only affect display.
    val paceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS
)

/**
 * Starting pace settings for each kind of activity -- the pace limits and distance target are kept
 * separately per activity. Walking and cycling are naturally far from running's defaults, so each
 * begins with its own sensible range; everything (units, warmup, break length, volume) that isn't
 * per-activity is shared. Pace is stored as seconds per km everywhere, including for the bike, whose
 * speed limits are shown to the user as km/h or mph.
 */
fun defaultSettingsFor(type: ActivityType): TrainingSettings = when (type) {
    ActivityType.RUN, ActivityType.STATIONARY_BIKE -> TrainingSettings()
    ActivityType.WALK -> TrainingSettings(
        fastestPaceSecPerKm = 420,
        slowestPaceSecPerKm = 780
    )
    ActivityType.BIKE -> TrainingSettings(
        fastestPaceSecPerKm = 100,   // 36 km/h
        slowestPaceSecPerKm = 240    // 15 km/h
    )
}
