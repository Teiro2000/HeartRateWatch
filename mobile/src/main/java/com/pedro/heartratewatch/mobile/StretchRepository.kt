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
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

private val Context.stretchDataStore by preferencesDataStore(name = "stretches")

/**
 * The routine for [day] (the curve work, the user's own exercises and the stretches drawn for that
 * day), which of its moves are ticked, and every day the whole routine was done.
 */
data class StretchState(
    val day: LocalDate? = null,
    val routine: List<Stretch> = emptyList(),
    val done: Set<String> = emptySet(),
    val completedDays: Set<LocalDate> = emptySet(),
    val curve: Curve = Curve(),
    val ownExercises: List<OwnExercise> = emptyList()
) {
    fun doneOn(today: LocalDate): Int = if (day == today) routine.count { it.id in done } else 0
}

class StretchRepository(private val context: Context) {

    private object Keys {
        val DAY = longPreferencesKey("routine_day")
        val ROUTINE = stringPreferencesKey("routine")
        val DONE = stringSetPreferencesKey("done")
        val COMPLETED = stringSetPreferencesKey("completed_days")
        val CURVE_UPPER = stringPreferencesKey("curve_upper")
        val CURVE_LOWER = stringPreferencesKey("curve_lower")
        val OWN = stringPreferencesKey("own_exercises")
    }

    val stateFlow: Flow<StretchState> = context.stretchDataStore.data.map(::read)

    private fun general(prefs: Preferences) = prefs[Keys.ROUTINE]?.split(",")?.mapNotNull(Stretches::byId).orEmpty()

    private fun read(prefs: Preferences): StretchState {
        fun side(name: String?) = name?.let { runCatching { Side.valueOf(it) }.getOrNull() }
        val curve = Curve(side(prefs[Keys.CURVE_UPPER]), side(prefs[Keys.CURVE_LOWER]))
        val own = parseOwn(prefs[Keys.OWN])
        val general = general(prefs)
        return StretchState(
            day = prefs[Keys.DAY]?.let(LocalDate::ofEpochDay),
            routine = if (general.isEmpty()) emptyList() else CurveWork.routine(curve, own, general),
            done = prefs[Keys.DONE].orEmpty(),
            completedDays = prefs[Keys.COMPLETED].orEmpty().mapNotNull { it.toLongOrNull()?.let(LocalDate::ofEpochDay) }.toSet(),
            curve = curve,
            ownExercises = own
        )
    }

    /** Draws today's stretches if there are none yet, avoiding the last ones. */
    suspend fun ensureToday(today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            if (prefs[Keys.DAY] != today.toEpochDay() || general(prefs).isEmpty()) {
                draw(prefs, today)
                prefs[Keys.DONE] = emptySet()
            }
        }
    }

    /** Swaps today's general stretches for different ones. A day already completed stays completed. */
    suspend fun shuffle(today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            val sameDay = prefs[Keys.DAY] == today.toEpochDay()
            val replaced = general(prefs).map { it.id }.toSet()
            draw(prefs, today)
            // The curve work doesn't change, so what's ticked of it stays ticked.
            prefs[Keys.DONE] = if (sameDay) prefs[Keys.DONE].orEmpty() - replaced else emptySet()
        }
    }

    private fun draw(prefs: MutablePreferences, today: LocalDate) {
        val previous = general(prefs).map { it.id }
        prefs[Keys.DAY] = today.toEpochDay()
        prefs[Keys.ROUTINE] = Stretches.pickRoutine(previous, withCurve = read(prefs).curve.isSet).joinToString(",") { it.id }
    }

    /** Saves the curve. Today's curve work changes with it, so that has to be ticked afresh. */
    suspend fun setCurve(curve: Curve, today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            val before = read(prefs)
            if (curve == before.curve) return@edit
            fun save(key: Preferences.Key<String>, side: Side?) {
                if (side == null) prefs.remove(key) else prefs[key] = side.name
            }
            save(Keys.CURVE_UPPER, curve.upper)
            save(Keys.CURVE_LOWER, curve.lower)
            prefs[Keys.DONE] = prefs[Keys.DONE].orEmpty().filterNot { it.startsWith("curve_") }.toSet()
            // Entering or clearing a curve changes how many general stretches go with it.
            if (curve.isSet != before.curve.isSet && prefs[Keys.DAY] == today.toEpochDay()) {
                draw(prefs, today)
            }
        }
    }

    suspend fun addOwnExercise(exercise: OwnExercise) {
        context.stretchDataStore.edit { prefs -> prefs[Keys.OWN] = ownToJson(parseOwn(prefs[Keys.OWN]) + exercise) }
    }

    suspend fun deleteOwnExercise(id: String, today: LocalDate = LocalDate.now()) {
        context.stretchDataStore.edit { prefs ->
            prefs[Keys.OWN] = ownToJson(parseOwn(prefs[Keys.OWN]).filterNot { it.id == id })
            // If that was the only thing left to do, the day is done.
            if (prefs[Keys.DAY] == today.toEpochDay() && allDone(read(prefs).routine, prefs[Keys.DONE].orEmpty())) {
                prefs[Keys.COMPLETED] = prefs[Keys.COMPLETED].orEmpty() + today.toEpochDay().toString()
            }
        }
    }

    private fun allDone(routine: List<Stretch>, done: Set<String>) = routine.isNotEmpty() && routine.all { it.id in done }

    /** Ticks or unticks a move of [day]'s routine; the day counts for the streak once they're all ticked. */
    suspend fun setDone(day: LocalDate, id: String, done: Boolean) {
        context.stretchDataStore.edit { prefs ->
            val state = read(prefs)
            if (state.day != day) return@edit
            val ticked = if (done) state.done + id else state.done - id
            prefs[Keys.DONE] = ticked
            val completed = prefs[Keys.COMPLETED].orEmpty()
            val key = day.toEpochDay().toString()
            if (allDone(state.routine, ticked)) prefs[Keys.COMPLETED] = completed + key
            // Unticking something in a finished routine takes the day back.
            else if (allDone(state.routine, state.done)) prefs[Keys.COMPLETED] = completed - key
        }
    }

    private fun ownToJson(list: List<OwnExercise>): String = JSONArray().also { array ->
        list.forEach {
            array.put(
                JSONObject().put("id", it.id).put("name", it.name).put("how", it.how).put("sides", it.sides.name)
                    .put("amount", it.amount).put("byBreaths", it.byBreaths)
            )
        }
    }.toString()

    private fun parseOwn(json: String?): List<OwnExercise> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                OwnExercise(
                    o.getString("id"), o.getString("name"), o.optString("how"),
                    runCatching { OwnSides.valueOf(o.getString("sides")) }.getOrDefault(OwnSides.NONE),
                    o.getInt("amount"), o.optBoolean("byBreaths")
                )
            }
        }.getOrDefault(emptyList())
    }
}
