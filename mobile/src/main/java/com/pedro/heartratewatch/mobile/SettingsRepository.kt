package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "training_settings")

/**
 * The cardio settings store.
 *
 * Pace and target settings are stored separately for each [ActivityType] -- walking and running
 * (or a bike ride) want very different ranges, and swapping between them shouldn't mean retyping
 * numbers. Units, warmup and break length are shared by all. Running keeps the original unsuffixed
 * storage keys, so existing running settings carry over; every other activity's keys end in
 * `_<ACTIVITY>`.
 */
class SettingsRepository(private val context: Context) {

    private object Shared {
        val WARMUP_SECONDS = intPreferencesKey("warmup_seconds")
        val BREAK_SECONDS = intPreferencesKey("break_seconds")
        val PACE_UNIT = stringPreferencesKey("pace_unit")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
    }

    private fun suffix(type: ActivityType) = if (type == ActivityType.RUN) "" else "_${type.name}"

    /** Settings for running -- what the shared fields (units and the like) are read from by screens that don't care which activity. */
    val settingsFlow: Flow<TrainingSettings> = settingsFlow(ActivityType.RUN)

    /** The settings that apply to [type]: its own pace limits and target plus the shared ones. */
    fun settingsFlow(type: ActivityType): Flow<TrainingSettings> =
        context.settingsDataStore.data.map { prefs -> read(prefs, type) }

    private fun read(prefs: Preferences, type: ActivityType): TrainingSettings {
        val d = defaultSettingsFor(type)
        val s = suffix(type)
        return TrainingSettings(
            paceAlertsEnabled = prefs[booleanPreferencesKey("pace_alerts_enabled$s")] ?: d.paceAlertsEnabled,
            fastestPaceSecPerKm = prefs[intPreferencesKey("fastest_pace_sec_per_km$s")] ?: d.fastestPaceSecPerKm,
            slowestPaceSecPerKm = prefs[intPreferencesKey("slowest_pace_sec_per_km$s")] ?: d.slowestPaceSecPerKm,
            warmupSeconds = prefs[Shared.WARMUP_SECONDS] ?: d.warmupSeconds,
            breakTimerSeconds = prefs[Shared.BREAK_SECONDS] ?: d.breakTimerSeconds,
            distanceTargetMeters = prefs[floatPreferencesKey("target_meters$s")]?.takeIf { it > 0f },
            paceUnit = prefs[Shared.PACE_UNIT]?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() }
                ?: DistanceUnit.KILOMETERS,
            distanceUnit = prefs[Shared.DISTANCE_UNIT]?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() }
                ?: DistanceUnit.KILOMETERS
        )
    }

    /** Saves [settings] as [type]'s (plus the shared fields). */
    suspend fun save(type: ActivityType, settings: TrainingSettings) {
        context.settingsDataStore.edit { prefs -> write(prefs, type, settings) }
    }

    /** Deletes the settings of removed features (see [RetiredData]); nothing is written when there are none. */
    suspend fun removeRetiredSettings() {
        context.settingsDataStore.edit { prefs ->
            prefs.asMap().keys.filter { RetiredData.isRetiredSetting(it.name) }.forEach { prefs.remove(it) }
        }
    }

    private fun write(prefs: MutablePreferences, type: ActivityType, settings: TrainingSettings) {
        val s = suffix(type)
        prefs[booleanPreferencesKey("pace_alerts_enabled$s")] = settings.paceAlertsEnabled
        prefs[intPreferencesKey("fastest_pace_sec_per_km$s")] = settings.fastestPaceSecPerKm
        prefs[intPreferencesKey("slowest_pace_sec_per_km$s")] = settings.slowestPaceSecPerKm
        prefs[floatPreferencesKey("target_meters$s")] = settings.distanceTargetMeters ?: -1f
        prefs[Shared.WARMUP_SECONDS] = settings.warmupSeconds
        prefs[Shared.BREAK_SECONDS] = settings.breakTimerSeconds
        prefs[Shared.PACE_UNIT] = settings.paceUnit.name
        prefs[Shared.DISTANCE_UNIT] = settings.distanceUnit.name
    }
}
