package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.stretchDataStore by preferencesDataStore(name = "stretches")

/** The routine for [day], which of its moves are ticked, and every day the whole routine was done. */
data class StretchState(
    val day: LocalDate? = null,
    val routine: List<Stretch> = emptyList(),
    val done: Set<String> = emptySet(),
    val completedDays: Set<LocalDate> = emptySet()
) {
    fun doneOn(today: LocalDate): Int = if (day == today) routine.count { it.id in done } else 0
}

class StretchRepository(private val context: Context) {

    private object Keys {
        val DAY = longPreferencesKey("routine_day")
        val ROUTINE = stringPreferencesKey("routine")
        val DONE = stringSetPreferencesKey("done")
        val COMPLETED = stringSetPreferencesKey("completed_days")
    }

    val stateFlow: Flow<StretchState> = context.stretchDataStore.data.map(::read)

    private fun routine(prefs: Preferences) = prefs[Keys.ROUTINE]?.split(",")?.mapNotNull(Stretches::byId).orEmpty()

    private fun read(prefs: Preferences) = StretchState(
        day = prefs[Keys.DAY]?.let(LocalDate::ofEpochDay),
        routine = routine(prefs),
        done = prefs[Keys.DONE].orEmpty(),
        completedDays = prefs[Keys.COMPLETED].orEmpty().mapNotNull { it.toLongOrNull()?.let(LocalDate::ofEpochDay) }.toSet()
    )

    /** Draws today's stretches if there are none yet, avoiding the last ones. */
    suspend fun ensureToday(today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            if (prefs[Keys.DAY] != today.toEpochDay() || routine(prefs).isEmpty()) {
                draw(prefs, today)
                prefs[Keys.DONE] = emptySet()
            }
        }
    }

    /** Swaps today's stretches for different ones. A day already completed stays completed. */
    suspend fun shuffle(today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            draw(prefs, today)
            prefs[Keys.DONE] = emptySet()
        }
    }

    private fun draw(prefs: MutablePreferences, today: LocalDate) {
        val previous = routine(prefs).map { it.id }
        prefs[Keys.DAY] = today.toEpochDay()
        prefs[Keys.ROUTINE] = Stretches.pickRoutine(previous).joinToString(",") { it.id }
    }

    /** Ticks or unticks a move of [day]'s routine; the day counts for the streak once they're all ticked. */
    suspend fun setDone(day: LocalDate, id: String, done: Boolean) {
        context.stretchDataStore.edit { prefs ->
            val state = read(prefs)
            if (state.day != day) return@edit
            val ticked = if (done) state.done + id else state.done - id
            prefs[Keys.DONE] = ticked
            val completed = prefs[Keys.COMPLETED].orEmpty()
            val key = day.toEpochDay().toString()
            fun allDone(done: Set<String>) = state.routine.isNotEmpty() && state.routine.all { it.id in done }
            if (allDone(ticked)) prefs[Keys.COMPLETED] = completed + key
            // Unticking something in a finished routine takes the day back.
            else if (allDone(state.done)) prefs[Keys.COMPLETED] = completed - key
        }
    }

    /** Deletes the extra settings and exercises an earlier version saved here. */
    suspend fun removeRetired() {
        context.stretchDataStore.edit { prefs ->
            RETIRED_KEYS.forEach { prefs.remove(stringPreferencesKey(it)) }
            // Ticks of moves that are no longer in the routine.
            val inRoutine = routine(prefs).map { it.id }.toSet()
            val done = prefs[Keys.DONE].orEmpty()
            if (done.any { it !in inRoutine }) prefs[Keys.DONE] = done.filter { it in inRoutine }.toSet()
        }
    }

    private companion object {
        val RETIRED_KEYS = listOf("curve_upper", "curve_lower", "own_exercises")
    }
}
