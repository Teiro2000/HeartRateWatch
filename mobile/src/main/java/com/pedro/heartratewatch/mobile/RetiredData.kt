package com.pedro.heartratewatch.mobile

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Erases for good what removed features saved on this phone: cardio history and routes with their
 * settings, XP and the old reminder, cardio personal bests, the food diary, its label photos and
 * the heart rate calibration, and the stretches with their reminder. Safe to run every time the app opens (it does nothing once they are
 * gone), so neither restoring an older backup nor Android's own app backup brings them back.
 */
object RetiredData {

    /** DataStores nothing reads any more. A restore ignores them too (see [Backup]). */
    val STORES = setOf(
        "run_history", "training_settings", "display_distance_unit", "selected_cardio",
        "progression_settings", "streak_reminder", "calories", "max_hr_calibration", "stretches", "stretch_reminder"
    )

    private val FOLDERS = listOf("routes", "food_photos")

    private val CHANNELS = listOf("phone_tracking", "streak_reminder", "personal_bests", "stretch_reminder")

    fun deleteFiles(filesDir: File, cacheDir: File) {
        STORES.forEach { File(filesDir, "datastore/$it.preferences_pb").delete() }
        FOLDERS.forEach { File(filesDir, it).deleteRecursively() }
        // Where the camera left the last photo of a nutrition label.
        File(cacheDir, "label_photos").deleteRecursively()
    }

    suspend fun purge(context: Context) {
        deleteFiles(context.filesDir, context.cacheDir)
        context.deleteSharedPreferences("custom_sounds")   // the cardio alert volume
        val notifications = context.getSystemService(NotificationManager::class.java)
        CHANNELS.forEach(notifications::deleteNotificationChannel)
        RecordsRepository(context).keepOnlyLifts()
        cancelStretchReminder(context)
    }

    /** The daily stretch reminder an earlier version set with the alarm manager, if one is still there. */
    private fun cancelStretchReminder(context: Context) = runCatching {
        val intent = Intent().setClassName(context, "com.pedro.heartratewatch.mobile.StretchReminderReceiver")
            .setAction("com.pedro.heartratewatch.mobile.STRETCH_REMIND")
        PendingIntent.getBroadcast(context, 4002, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            context.getSystemService(AlarmManager::class.java).cancel(it)
            it.cancel()
        }
    }
}
