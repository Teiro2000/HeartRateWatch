package com.pedro.heartratewatch.mobile

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.workoutDataStore by preferencesDataStore(name = "workouts")

/**
 * Everything the Workout side of the app stores: the exercise database, templates, finished
 * workouts, and the one workout currently in progress.
 * Each is a small JSON string in a Preferences DataStore -- same approach as RunHistoryRepository,
 * and plenty for notepad-sized data without adding a database dependency.
 */
class WorkoutRepository(private val context: Context) {

    private object Keys {
        val EXERCISES = stringPreferencesKey("exercises")
        val TEMPLATES = stringPreferencesKey("templates")
        val HISTORY = stringPreferencesKey("history")
        val ACTIVE = stringPreferencesKey("active")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val PLANK_ADDED = booleanPreferencesKey("plank_added")
        val DATA_FIXES = booleanPreferencesKey("data_fixes_2026_12")
    }

    /**
     * Once: the clean-ups in [DataFixes] (removed exercises, and curls logged with both arms). A copy of the workout data
     * is kept first, in "fix-backups" next to the app's other files, and the same fixes run again after a restore of
     * a backup made before them.
     */
    suspend fun applyDataFixes() {
        if (context.workoutDataStore.data.first()[Keys.DATA_FIXES] == true) return
        runCatching {
            val file = File(context.filesDir, "datastore/workouts.preferences_pb")
            val copy = File(File(context.filesDir, "fix-backups").also { it.mkdirs() }, "workouts-before-fixes.preferences_pb")
            if (file.exists() && !copy.exists()) file.copyTo(copy)
        }
        RecordsRepository(context).removeForExercises(DataFixes::isRemoved)
        context.workoutDataStore.edit { prefs ->
            if (prefs[Keys.DATA_FIXES] == true) return@edit
            val removedIds = prefs[Keys.EXERCISES]?.let(::parseExercises).orEmpty().filter { DataFixes.isRemoved(it.name) }.map { it.id }.toSet()
            prefs[Keys.EXERCISES]?.let { json -> prefs[Keys.EXERCISES] = exercisesToJson(parseExercises(json).filterNot { it.id in removedIds }) }
            prefs[Keys.TEMPLATES]?.let { json -> prefs[Keys.TEMPLATES] = templatesToJson(DataFixes.withoutExercises(parseTemplates(json), removedIds)) }
            prefs[Keys.HISTORY]?.let { json ->
                val history = DataFixes.withoutExercisesLogged(parseWorkouts(json), removedIds)
                prefs[Keys.HISTORY] = workoutsToJson(DataFixes.halveBothArmCurls(history))
            }
            prefs[Keys.ACTIVE]?.let { json ->
                prefs[Keys.ACTIVE] = workoutToJson(DataFixes.withoutExercisesLogged(listOf(parseWorkout(JSONObject(json))), removedIds).single()).toString()
            }
            prefs[Keys.DATA_FIXES] = true
        }
    }

    /** Once: gives an exercise list saved before planks existed a time-based "Plank" (deleting it later sticks). */
    suspend fun ensurePlank() {
        if (context.workoutDataStore.data.first()[Keys.PLANK_ADDED] == true) return
        context.workoutDataStore.edit { prefs ->
            prefs[Keys.EXERCISES]?.let { prefs[Keys.EXERCISES] = exercisesToJson(withPlank(parseExercises(it))) }
            prefs[Keys.PLANK_ADDED] = true
        }
    }

    val exercisesFlow: Flow<List<Exercise>> = context.workoutDataStore.data.map { prefs ->
        prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
    }

    val templatesFlow: Flow<List<WorkoutTemplate>> = context.workoutDataStore.data.map { prefs ->
        prefs[Keys.TEMPLATES]?.let(::parseTemplates).orEmpty()
    }

    /** Finished workouts, newest first. */
    val historyFlow: Flow<List<WorkoutLog>> = context.workoutDataStore.data.map { prefs ->
        prefs[Keys.HISTORY]?.let(::parseWorkouts).orEmpty().sortedByDescending { it.startedAtMillis }
    }

    val activeFlow: Flow<WorkoutLog?> = context.workoutDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE]?.let { parseWorkout(JSONObject(it)) }
    }

    val weightUnitFlow: Flow<WeightUnit> = context.workoutDataStore.data.map { prefs ->
        prefs[Keys.WEIGHT_UNIT]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.LB
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.workoutDataStore.edit { it[Keys.WEIGHT_UNIT] = unit.name }
    }

    suspend fun addExercise(name: String, timed: Boolean = looksTimed(name)): Exercise {
        val exercise = Exercise(id = newId(), name = name.capitalizedWords(), timed = timed)
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
            prefs[Keys.EXERCISES] = exercisesToJson(current + exercise)
        }
        return exercise
    }

    suspend fun deleteExercises(ids: Set<String>) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
            prefs[Keys.EXERCISES] = exercisesToJson(current.filterNot { it.id in ids })
        }
    }

    suspend fun deleteExercise(id: String) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
            prefs[Keys.EXERCISES] = exercisesToJson(current.filterNot { it.id == id })
        }
    }

    /** Puts back any built-in exercise that was deleted, leaving everything else as it is. */
    suspend fun restoreDefaultExercises() {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
            val missing = DEFAULT_EXERCISES.filter { default -> current.none { it.id == default.id } }
            prefs[Keys.EXERCISES] = exercisesToJson(current + missing)
        }
    }

    suspend fun saveTemplate(template: WorkoutTemplate) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.TEMPLATES]?.let(::parseTemplates).orEmpty()
            val updated = if (current.any { it.id == template.id }) {
                current.map { if (it.id == template.id) template else it }
            } else {
                current + template
            }
            prefs[Keys.TEMPLATES] = templatesToJson(updated)
        }
    }

    /** Saves a new order for the templates; any not named in [orderedIds] keep their place at the end. */
    suspend fun reorderTemplates(orderedIds: List<String>) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.TEMPLATES]?.let(::parseTemplates).orEmpty()
            val position = orderedIds.withIndex().associate { (index, id) -> id to index }
            prefs[Keys.TEMPLATES] = templatesToJson(current.sortedBy { position[it.id] ?: Int.MAX_VALUE })
        }
    }

    suspend fun deleteTemplate(id: String) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.TEMPLATES]?.let(::parseTemplates).orEmpty()
            prefs[Keys.TEMPLATES] = templatesToJson(current.filterNot { it.id == id })
        }
    }

    /** Saves (or, with null, clears) the in-progress workout, so it survives the app closing. */
    suspend fun saveActive(workout: WorkoutLog?) {
        context.workoutDataStore.edit { prefs ->
            if (workout == null) prefs.remove(Keys.ACTIVE) else prefs[Keys.ACTIVE] = workoutToJson(workout).toString()
        }
    }

    /** Moves the in-progress workout into history. */
    suspend fun finish(workout: WorkoutLog) {
        context.workoutDataStore.edit { prefs ->
            val finished = workout.copy(
                finishedAtMillis = System.currentTimeMillis(),
                exercises = workout.exercises.map { it.copy(done = false) }
            )
            val current = prefs[Keys.HISTORY]?.let(::parseWorkouts).orEmpty()
            prefs[Keys.HISTORY] = workoutsToJson(current + finished)
            prefs.remove(Keys.ACTIVE)
        }
    }

    /**
     * Adds imported workouts to history (a workout with the same id as an earlier import is
     * replaced, so importing the same sheet twice doesn't duplicate anything) and any exercises
     * they introduced to the database.
     */
    suspend fun importWorkouts(workouts: List<WorkoutLog>, newExercises: List<Exercise>) {
        context.workoutDataStore.edit { prefs ->
            val exercises = prefs[Keys.EXERCISES]?.let(::parseExercises) ?: DEFAULT_EXERCISES
            val known = exercises.map { it.id }.toSet()
            prefs[Keys.EXERCISES] = exercisesToJson(exercises + newExercises.filter { it.id !in known })

            val replacing = workouts.map { it.id }.toSet()
            val history = prefs[Keys.HISTORY]?.let(::parseWorkouts).orEmpty().filterNot { it.id in replacing }
            prefs[Keys.HISTORY] = workoutsToJson(history + workouts)
        }
    }

    suspend fun deleteWorkout(id: String) {
        context.workoutDataStore.edit { prefs ->
            val current = prefs[Keys.HISTORY]?.let(::parseWorkouts).orEmpty()
            prefs[Keys.HISTORY] = workoutsToJson(current.filterNot { it.id == id })
        }
    }

    suspend fun deleteAllWorkouts() {
        context.workoutDataStore.edit { prefs -> prefs[Keys.HISTORY] = workoutsToJson(emptyList()) }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }

    // ---- JSON ----

    private fun exercisesToJson(list: List<Exercise>) = JSONArray().also { arr ->
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("builtIn", it.builtIn).put("timed", it.timed))
        }
    }.toString()

    private fun parseExercises(json: String): List<Exercise> = JSONArray(json).let { arr ->
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Exercise(
                o.getString("id"), o.getString("name").capitalizedWords(), o.optBoolean("builtIn", false),
                o.optBoolean("timed", false)
            )
        }
    }

    private fun templatesToJson(list: List<WorkoutTemplate>) = JSONArray().also { arr ->
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("exerciseIds", JSONArray(it.exerciseIds))
            )
        }
    }.toString()

    private fun parseTemplates(json: String): List<WorkoutTemplate> = JSONArray(json).let { arr ->
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val ids = o.getJSONArray("exerciseIds")
            WorkoutTemplate(o.getString("id"), o.getString("name"), (0 until ids.length()).map(ids::getString))
        }
    }

    private fun workoutsToJson(list: List<WorkoutLog>) = JSONArray().also { arr ->
        list.forEach { arr.put(workoutToJson(it)) }
    }.toString()

    private fun parseWorkouts(json: String): List<WorkoutLog> = JSONArray(json).let { arr ->
        (0 until arr.length()).map { parseWorkout(arr.getJSONObject(it)) }
    }

    private fun workoutToJson(w: WorkoutLog): JSONObject = JSONObject()
        .put("id", w.id)
        .put("startedAt", w.startedAtMillis)
        .put("finishedAt", w.finishedAtMillis ?: JSONObject.NULL)
        .put("templateName", w.templateName)
        .put("note", w.note)
        .put("templateId", w.templateId ?: JSONObject.NULL)
        .put("exercises", JSONArray().also { exercises ->
            w.exercises.forEach { e ->
                exercises.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("exerciseId", e.exerciseId)
                        .put("exerciseName", e.exerciseName)
                        .put("intensity", e.intensity?.name ?: JSONObject.NULL)
                        .put("note", e.note)
                        .apply { if (e.done) put("done", true) }
                        .apply { if (e.timed) put("timed", true) }
                        .put("sets", JSONArray().also { sets ->
                            e.sets.forEach { s ->
                                sets.put(
                                    JSONObject()
                                        .put("id", s.id)
                                        .put("weight", s.weight ?: JSONObject.NULL)
                                        .put("reps", s.reps ?: JSONObject.NULL)
                                        .apply { s.seconds?.let { put("seconds", it) } }
                                )
                            }
                        })
                )
            }
        })

    private fun parseWorkout(o: JSONObject): WorkoutLog {
        val exercises = o.getJSONArray("exercises")
        return WorkoutLog(
            id = o.getString("id"),
            startedAtMillis = o.getLong("startedAt"),
            finishedAtMillis = if (o.isNull("finishedAt")) null else o.getLong("finishedAt"),
            templateName = o.getString("templateName"),
            note = o.optString("note", ""),
            templateId = if (o.isNull("templateId")) null else o.optString("templateId"),
            exercises = (0 until exercises.length()).map { i ->
                val e = exercises.getJSONObject(i)
                val sets = e.getJSONArray("sets")
                ExerciseLog(
                    id = e.getString("id"),
                    exerciseId = e.getString("exerciseId"),
                    exerciseName = e.getString("exerciseName").capitalizedWords(),
                    intensity = if (e.isNull("intensity")) null else {
                        runCatching { Intensity.valueOf(e.getString("intensity")) }.getOrNull()
                    },
                    note = e.optString("note", ""),
                    done = e.optBoolean("done", false),
                    timed = e.optBoolean("timed", false),
                    sets = (0 until sets.length()).map { j ->
                        val s = sets.getJSONObject(j)
                        LoggedSet(
                            id = s.getString("id"),
                            weight = if (s.isNull("weight")) null else s.getDouble("weight"),
                            reps = if (s.isNull("reps")) null else s.getInt("reps"),
                            seconds = if (s.isNull("seconds")) null else s.getInt("seconds")
                        )
                    }
                )
            }
        )
    }
}
