package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.runHistoryDataStore by preferencesDataStore(name = "run_history")

/**
 * Local history of completed cardio sessions, added to when phone tracking stops (see
 * [SessionIngest]). Stored as a delimited string (see [RunCsv]) to avoid pulling in a JSON
 * dependency for this. No cap on how many sessions are kept -- each record is under 100 bytes, so
 * even a few thousand sessions is a trivial amount of text for Preferences DataStore, and capping it
 * would silently break both the leaderboard and CSV export.
 */
class RunHistoryRepository(private val context: Context) {

    private object Keys {
        val HISTORY = stringPreferencesKey("history")
        val STARS_AWARDED = booleanPreferencesKey("stars_awarded")
    }

    /** Most recent run first. */
    val historyFlow: Flow<List<RunSummary>> = context.runHistoryDataStore.data.map { prefs ->
        RunCsv.parse(prefs[Keys.HISTORY]).sortedByDescending { it.startedAtMillis }
    }

    /** The distance target set for each kind of activity right now. */
    private suspend fun currentTargets(): Map<ActivityType, Float?> {
        val settings = SettingsRepository(context)
        return ActivityType.entries.associateWith { settings.settingsFlow(it).first().distanceTargetMeters }
    }

    /** True if [run] already has its star, or covers at least the current target for its activity. */
    private fun starred(run: RunSummary, targets: Map<ActivityType, Float?>): Boolean =
        run.reachedTarget || targets[run.activityType]?.let { run.distanceMeters >= it } == true

    /** Adds a session; returns false (and changes nothing) if one with the same start time is already saved. */
    suspend fun addRun(summary: RunSummary): Boolean {
        val targets = currentTargets()
        var added = false
        context.runHistoryDataStore.edit { prefs ->
            val existing = RunCsv.parse(prefs[Keys.HISTORY])
            if (existing.none { it.startedAtMillis == summary.startedAtMillis }) {
                prefs[Keys.HISTORY] = RunCsv.serialize(existing + summary.copy(reachedTarget = starred(summary, targets)))
                added = true
            }
        }
        return added
    }

    /** Identifies a run by its start time, which is unique per run. */
    suspend fun removeRun(startedAtMillis: Long) {
        context.runHistoryDataStore.edit { prefs ->
            val updated = RunCsv.parse(prefs[Keys.HISTORY]).filterNot { it.startedAtMillis == startedAtMillis }
            prefs[Keys.HISTORY] = RunCsv.serialize(updated)
        }
        RouteStore(context).delete(startedAtMillis)
    }

    suspend fun removeAllRuns() {
        context.runHistoryDataStore.edit { prefs -> prefs[Keys.HISTORY] = RunCsv.serialize(emptyList()) }
        RouteStore(context).deleteAll()
    }

    /** Sets a workout's distance -- used to fill in a stationary bike ride after the fact. */
    suspend fun updateDistance(startedAtMillis: Long, distanceMeters: Float) {
        val targets = currentTargets()
        context.runHistoryDataStore.edit { prefs ->
            val updated = RunCsv.parse(prefs[Keys.HISTORY]).map {
                if (it.startedAtMillis == startedAtMillis) {
                    val changed = it.copy(distanceMeters = distanceMeters)
                    changed.copy(reachedTarget = starred(changed, targets))
                } else it
            }
            prefs[Keys.HISTORY] = RunCsv.serialize(updated)
        }
    }

    /** Sets the weight carried on a walk (rucking), in lb; 0 clears it. */
    suspend fun updatePackWeight(startedAtMillis: Long, packWeightLb: Float) {
        context.runHistoryDataStore.edit { prefs ->
            val updated = RunCsv.parse(prefs[Keys.HISTORY]).map {
                if (it.startedAtMillis == startedAtMillis) it.copy(packWeightLb = packWeightLb) else it
            }
            prefs[Keys.HISTORY] = RunCsv.serialize(updated)
        }
    }

    /**
     * Merges in runs from an imported file, skipping any whose start time already exists so a
     * re-import (or importing an export that overlaps current history) doesn't create duplicates.
     * Returns how many were actually added.
     */
    suspend fun importRuns(runs: List<RunSummary>): Int {
        var added = 0
        val targets = currentTargets()
        context.runHistoryDataStore.edit { prefs ->
            val existing = RunCsv.parse(prefs[Keys.HISTORY])
            val existingStarts = existing.mapTo(HashSet()) { it.startedAtMillis }
            val toAdd = runs.filterNot { it.startedAtMillis in existingStarts }
                .map { it.copy(reachedTarget = starred(it, targets)) }
            added = toAdd.size
            prefs[Keys.HISTORY] = RunCsv.serialize(existing + toAdd)
        }
        return added
    }

    /**
     * One time only: gives the star to every run that meets the target as it stands now, which is
     * exactly the set that was showing a star before stars were saved with each run. From then on a
     * star is only ever earned when a session is saved (or a bike distance is entered) and never
     * changes with the target.
     */
    suspend fun awardStarsOnce() {
        if (context.runHistoryDataStore.data.first()[Keys.STARS_AWARDED] == true) return
        val targets = currentTargets()
        context.runHistoryDataStore.edit { prefs ->
            val updated = RunCsv.parse(prefs[Keys.HISTORY]).map { it.copy(reachedTarget = starred(it, targets)) }
            prefs[Keys.HISTORY] = RunCsv.serialize(updated)
            prefs[Keys.STARS_AWARDED] = true
        }
    }

    suspend fun exportCsv(): String {
        val runs = historyFlow.first().sortedBy { it.startedAtMillis }
        return RunCsv.HEADER + "\n" + RunCsv.serialize(runs)
    }
}
