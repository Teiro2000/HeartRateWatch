package com.pedro.heartratewatch.mobile

import java.io.File

/**
 * What removed features saved on the phone, and deleting it for good: the food diary and its label photos,
 * the max heart rate calibration, and the heart rate and Strava settings. Run whenever the app opens (it does
 * nothing once they are gone), so restoring an older backup doesn't bring them back.
 */
object RetiredData {

    private val FILES = listOf(
        "datastore/calories.preferences_pb",
        "datastore/max_hr_calibration.preferences_pb",
        "food_photos"
    )

    /** Names of settings that are no longer used; each could also be saved per activity, with `_<ACTIVITY>` on the end. */
    private val SETTINGS = listOf(
        "hr_alerts_enabled", "lower_bpm", "upper_bpm", "threshold_mode", "lower_percent", "upper_percent",
        "manual_max_hr", "launch_strava_on_start"
    )

    fun deleteFiles(filesDir: File, cacheDir: File) {
        FILES.forEach { File(filesDir, it).deleteRecursively() }
        // Where the camera left the last photo of a nutrition label.
        File(cacheDir, "label_photos").deleteRecursively()
    }

    fun isRetiredSetting(name: String): Boolean = SETTINGS.any { name == it || name.startsWith("${it}_") }
}
