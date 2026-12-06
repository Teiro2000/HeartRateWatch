package com.pedro.heartratewatch.mobile

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val Context.stretchReminderDataStore by preferencesDataStore(name = "stretch_reminder")

/** Whether the daily stretch reminder is on (it starts out on), and the time of day it goes off. */
data class StretchReminderConfig(val enabled: Boolean = true, val hour: Int = 18, val minute: Int = 0)

class StretchReminderRepository(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val HOUR = intPreferencesKey("hour")
        val MINUTE = intPreferencesKey("minute")
        val ASKED = booleanPreferencesKey("asked_permission")
    }

    val configFlow: Flow<StretchReminderConfig> = context.stretchReminderDataStore.data.map {
        val default = StretchReminderConfig()
        StretchReminderConfig(it[Keys.ENABLED] ?: default.enabled, it[Keys.HOUR] ?: default.hour, it[Keys.MINUTE] ?: default.minute)
    }

    suspend fun save(config: StretchReminderConfig) {
        context.stretchReminderDataStore.edit {
            it[Keys.ENABLED] = config.enabled
            it[Keys.HOUR] = config.hour
            it[Keys.MINUTE] = config.minute
        }
        StretchReminder.schedule(context, config)
    }

    suspend fun current(): StretchReminderConfig = configFlow.first()

    /** True the first time only: when the app should ask for the notification permission by itself. */
    suspend fun takePermissionAsk(): Boolean {
        if (context.stretchReminderDataStore.data.first()[Keys.ASKED] == true) return false
        context.stretchReminderDataStore.edit { it[Keys.ASKED] = true }
        return true
    }
}

/**
 * The daily "time to stretch" notification. An alarm goes off at the chosen time each day, and the
 * receiver posts the notification unless today's routine is already done. The alarm is inexact (it
 * can land a few minutes late while the phone is idle), which avoids needing the exact-alarm permission.
 */
object StretchReminder {
    private const val CHANNEL_ID = "stretch_reminder"
    private const val NOTIFICATION_ID = 4001
    private const val REQUEST_CODE = 4002

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, StretchReminderReceiver::class.java).setAction(StretchReminderReceiver.ACTION_REMIND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Sets (or cancels) the next alarm: today at the chosen time if that's still ahead, else tomorrow. */
    fun schedule(context: Context, config: StretchReminderConfig) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = alarmIntent(context)
        if (!config.enabled) {
            alarms.cancel(intent)
            return
        }
        val zone = ZoneId.systemDefault()
        val next = nextTime(config, LocalDateTime.now(zone))
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(zone).toInstant().toEpochMilli(), intent)
    }

    internal fun nextTime(config: StretchReminderConfig, now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(config.hour, config.minute)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal fun reminderText(routineMinutes: Int?, streak: Int): String {
        val length = routineMinutes?.let { "About $it minutes." } ?: "A few minutes is all it takes."
        return if (streak > 0) "$length Keep your $streak-day streak going." else length
    }

    internal fun notify(context: Context, state: StretchState, today: LocalDate) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Stretch reminder", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivities(
            context, 0,
            // Back from the stretches goes to the main menu.
            arrayOf(
                Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                Intent(context, StretchActivity::class.java)
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val minutes = state.routine.takeIf { state.day == today && it.isNotEmpty() }?.let(Stretches::minutes)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_streak)
            .setContentTitle("Time for today's stretches")
            .setContentText(reminderText(minutes, Stretches.streakDays(state.completedDays, today)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}

/** Fires the daily alarm, and re-arms it after a reboot, an app update or a clock/timezone change. */
class StretchReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val config = StretchReminderRepository(app).current()
                if (config.enabled && intent.action == ACTION_REMIND) {
                    val today = LocalDate.now()
                    val state = StretchRepository(app).stateFlow.first()
                    if (today !in state.completedDays) StretchReminder.notify(app, state, today)
                }
                StretchReminder.schedule(app, config)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "com.pedro.heartratewatch.mobile.STRETCH_REMIND"
    }
}
