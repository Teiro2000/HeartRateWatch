package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** Something that just beat your previous best ("Squat: new est. 1RM 250 lb"), and when. */
data class RecordEvent(val timeMillis: Long, val text: String)

/** Whether a saved record is a lift's (see [workoutRecords]) rather than one from the removed cardio side. */
internal fun isLiftRecord(text: String): Boolean =
    listOf(": new est. 1RM ", ": heaviest set ", ": longest hold ").any { it in text }

private val Context.recordsDataStore by preferencesDataStore(name = "records")

/**
 * Every personal best set so far, newest last, plus how far the person has seen: anything after
 * [seenUpToFlow] is new and shows as a banner on the main menu until dismissed. The weekly recap
 * reads the same list to show the week's bests.
 */
class RecordsRepository(private val context: Context) {

    private val eventsKey = stringPreferencesKey("events")
    private val seenKey = longPreferencesKey("seen_up_to")

    val eventsFlow: Flow<List<RecordEvent>> = context.recordsDataStore.data.map { parse(it[eventsKey]) }

    /** Records set since the banner was last dismissed. */
    val pendingFlow: Flow<List<RecordEvent>> = context.recordsDataStore.data.map { prefs ->
        val seen = prefs[seenKey] ?: 0L
        parse(prefs[eventsKey]).filter { it.timeMillis > seen }
    }

    suspend fun add(events: List<RecordEvent>) {
        if (events.isEmpty()) return
        context.recordsDataStore.edit { prefs ->
            prefs[eventsKey] = toJson((parse(prefs[eventsKey]) + events).takeLast(MAX_EVENTS))
        }
    }

    /** Drops every record that isn't a lift's. */
    suspend fun keepOnlyLifts() {
        if (eventsFlow.first().all { isLiftRecord(it.text) }) return
        context.recordsDataStore.edit { prefs ->
            prefs[eventsKey] = toJson(parse(prefs[eventsKey]).filter { isLiftRecord(it.text) })
        }
    }

    /** Drops the records of exercises that were removed: each reads "Exercise name: ...". */
    suspend fun removeForExercises(isRemoved: (String) -> Boolean) {
        if (eventsFlow.first().none { isRemoved(it.text.substringBefore(":")) }) return
        context.recordsDataStore.edit { prefs ->
            prefs[eventsKey] = toJson(parse(prefs[eventsKey]).filterNot { isRemoved(it.text.substringBefore(":")) })
        }
    }

    /** Hides the banner for everything recorded so far. */
    suspend fun markSeen() {
        val newest = eventsFlow.first().maxOfOrNull { it.timeMillis } ?: return
        context.recordsDataStore.edit { it[seenKey] = newest }
    }

    private fun toJson(events: List<RecordEvent>): String = JSONArray().also { arr ->
        events.forEach { arr.put(JSONObject().put("t", it.timeMillis).put("text", it.text)) }
    }.toString()

    private fun parse(json: String?): List<RecordEvent> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            JSONArray(json).let { arr -> List(arr.length()) { i -> arr.getJSONObject(i).let { RecordEvent(it.getLong("t"), it.getString("text")) } } }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val MAX_EVENTS = 300
    }
}
