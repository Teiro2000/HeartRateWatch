package com.pedro.heartratewatch.mobile

import java.time.LocalDate
import java.time.ZoneId

/**
 * One-time clean-ups of the saved workouts (run once by [WorkoutRepository.applyDataFixes]):
 *  - exercises that were removed for good: the exercise itself, its sets in every workout, and its place in templates;
 *  - dumbbell curls logged with both arms up to and including [BOTH_ARMS_THROUGH], which are halved to one arm like the rest.
 */
object DataFixes {

    /** Names as they are saved or typed, matched ignoring case, spacing and hyphens (so "Wide Pull-Ups" is "wide pull ups"). */
    private val REMOVED = setOf(
        "standing face pull", "standing face pulls",
        "chest press", "chest presses",
        "standing calf raise", "standing calf raises",
        "wide pull up", "wide pull ups", "wide pullup", "wide pullups",
        "single leg dumbbell hip thrust", "single leg dumbbell hip thrusts"
    )

    private const val CURL = "dumbbell curl"

    /** Dumbbell curls up to and including this day were done with both arms, so their weight was the pair. */
    val BOTH_ARMS_THROUGH: LocalDate = LocalDate.of(2026, 6, 22)

    fun normalize(name: String): String = name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    fun isRemoved(name: String): Boolean = normalize(name) in REMOVED

    fun withoutExercises(templates: List<WorkoutTemplate>, ids: Set<String>): List<WorkoutTemplate> =
        templates.map { it.copy(exerciseIds = it.exerciseIds.filterNot { id -> id in ids }) }

    /** The workouts without the removed exercises' sets, whether matched by id or by the name copied into the log. */
    fun withoutExercisesLogged(workouts: List<WorkoutLog>, ids: Set<String>): List<WorkoutLog> =
        workouts.map { w -> w.copy(exercises = w.exercises.filterNot { it.exerciseId in ids || isRemoved(it.exerciseName) }) }

    /** Halves every set weight of "Dumbbell Curl" in workouts that started on or before [BOTH_ARMS_THROUGH] (in [zone]). */
    fun halveBothArmCurls(workouts: List<WorkoutLog>, zone: ZoneId = ZoneId.systemDefault()): List<WorkoutLog> {
        val cutoff = BOTH_ARMS_THROUGH.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return workouts.map { w ->
            if (w.startedAtMillis >= cutoff) w
            else w.copy(exercises = w.exercises.map { e ->
                if (normalize(e.exerciseName) != CURL) e
                else e.copy(sets = e.sets.map { s -> s.weight?.let { s.copy(weight = it / 2) } ?: s })
            })
        }
    }
}
