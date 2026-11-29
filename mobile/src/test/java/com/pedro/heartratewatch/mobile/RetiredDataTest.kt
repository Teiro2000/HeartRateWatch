package com.pedro.heartratewatch.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RetiredDataTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun File.make(path: String) = File(this, path).also { it.parentFile!!.mkdirs(); it.writeText("x") }

    @Test
    fun onlyTheRemovedFeaturesFilesAreDeleted() {
        val files = folder.newFolder("files")
        val cache = folder.newFolder("cache")
        val gone = listOf(
            files.make("datastore/calories.preferences_pb"),
            files.make("datastore/max_hr_calibration.preferences_pb"),
            files.make("food_photos/a.jpg"),
            cache.make("label_photos/label.jpg")
        )
        val kept = listOf(
            "run_history", "training_settings", "workouts", "records", "progression_settings",
            "selected_cardio", "display_distance_unit", "theme_preference", "streak_reminder"
        ).map { files.make("datastore/$it.preferences_pb") } + files.make("routes/1.bin") + cache.make("other.tmp")

        RetiredData.deleteFiles(files, cache)
        gone.forEach { assertFalse(it.path, it.exists()) }
        assertFalse(File(files, "food_photos").exists())
        kept.forEach { assertTrue(it.path, it.exists()) }

        // Running again with nothing left to delete is fine.
        RetiredData.deleteFiles(files, cache)
        kept.forEach { assertTrue(it.path, it.exists()) }
    }

    @Test
    fun onlyTheRemovedSettingsAreRetired() {
        listOf(
            "hr_alerts_enabled", "hr_alerts_enabled_WALK", "lower_bpm", "upper_bpm_BIKE", "threshold_mode",
            "lower_percent", "upper_percent_STATIONARY_BIKE", "manual_max_hr", "launch_strava_on_start_WALK"
        ).forEach { assertTrue(it, RetiredData.isRetiredSetting(it)) }
        listOf(
            "pace_alerts_enabled", "pace_alerts_enabled_BIKE", "fastest_pace_sec_per_km", "slowest_pace_sec_per_km_WALK",
            "target_meters", "target_meters_STATIONARY_BIKE", "warmup_seconds", "break_seconds", "pace_unit", "distance_unit"
        ).forEach { assertFalse(it, RetiredData.isRetiredSetting(it)) }
    }
}
