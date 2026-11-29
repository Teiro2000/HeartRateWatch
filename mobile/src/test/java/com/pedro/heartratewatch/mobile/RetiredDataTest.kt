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
        val gone = RetiredData.STORES.map { files.make("datastore/$it.preferences_pb") } + listOf(
            files.make("routes/1.bin"),
            files.make("food_photos/a.jpg"),
            cache.make("label_photos/label.jpg")
        )
        val kept = listOf("workouts", "records", "profile", "stretches", "stretch_reminder", "theme_preference")
            .map { files.make("datastore/$it.preferences_pb") } + cache.make("other.tmp")

        RetiredData.deleteFiles(files, cache)
        gone.forEach { assertFalse(it.path, it.exists()) }
        assertFalse(File(files, "routes").exists())
        assertFalse(File(files, "food_photos").exists())
        kept.forEach { assertTrue(it.path, it.exists()) }

        // Running again with nothing left to delete is fine.
        RetiredData.deleteFiles(files, cache)
        kept.forEach { assertTrue(it.path, it.exists()) }
    }
}
