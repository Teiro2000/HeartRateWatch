package com.pedro.heartratewatch.mobile

/** How hard an exercise felt, picked per exercise with the red/yellow/green buttons. */
enum class Intensity(val label: String) {
    HARD("Hard"),
    OK("OK"),
    EASY("Easy")
}

/**
 * Weights are always STORED in pounds and converted only for display/entry, so switching units
 * never rewrites history: a workout logged in lb reads correctly in kg and vice versa.
 */
enum class WeightUnit(val symbol: String, private val lbPerUnit: Double) {
    LB("lb", 1.0),
    KG("kg", 2.2046226218);

    fun fromLb(lb: Double): Double = lb / lbPerUnit
    fun toLb(value: Double): Double = value * lbPerUnit
}

/**
 * One entry in the exercise database. Built-ins ship with the app but can be deleted like any other (and restored).
 * A [timed] exercise (a plank, say) is logged as how long each set was held instead of weight and reps.
 */
data class Exercise(val id: String, val name: String, val builtIn: Boolean = false, val timed: Boolean = false)

/** A reusable workout (e.g. "Leg day"): just an ordered list of exercises to start from. */
data class WorkoutTemplate(val id: String, val name: String, val exerciseIds: List<String>)

/**
 * One set: weight and reps, or for a timed exercise how many [seconds] it was held. Any field can be
 * blank while it's still being filled in.
 */
data class LoggedSet(val id: String, val weight: Double? = null, val reps: Int? = null, val seconds: Int? = null)

/**
 * One exercise within a workout. [exerciseName] is copied in rather than looked up, so history
 * still reads correctly after an exercise is deleted from the database.
 */
data class ExerciseLog(
    val id: String,
    val exerciseId: String,
    val exerciseName: String,
    val sets: List<LoggedSet> = emptyList(),
    val intensity: Intensity? = null,
    val note: String = "",
    /** Ticked with the "Done" button during a workout, only to see at a glance what's finished. Never kept in history. */
    val done: Boolean = false,
    /** Copied from the exercise, like its name: the sets are times rather than weight and reps. */
    val timed: Boolean = false
) {
    /** Whether any set has something typed in (a blank set doesn't count). */
    val hasData: Boolean get() = sets.any { it.hasData }
}

val LoggedSet.hasData: Boolean get() = weight != null || reps != null || seconds != null

/** 75 -> "1:15". */
fun formatSeconds(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** A workout in progress (finishedAtMillis == null) or in history. */
data class WorkoutLog(
    val id: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    val templateName: String,
    val exercises: List<ExerciseLog>,
    /** A general comment on the whole workout, separate from each exercise's own note. */
    val note: String = "",
    /** The template it was started from, if any -- what powers "recently used" on the start screen. */
    val templateId: String? = null
)

/** "lat pulldown" -> "Lat Pulldown", "chin-up" -> "Chin-Up": every word (and hyphenated part) starts with a capital. */
fun String.capitalizedWords(): String =
    trim().replace(Regex("""(^|[\s-])(\p{Ll})""")) { it.groupValues[1] + it.groupValues[2].uppercase() }

/**
 * Total weight lifted in the calendar month containing [nowMillis], in lb: weight x reps summed over
 * every set. Sets without a weight or reps count for nothing, and assisted (negative) weights are
 * skipped since they aren't weight moved.
 */
fun monthlyVolumeLb(history: List<WorkoutLog>, nowMillis: Long = System.currentTimeMillis()): Double {
    val month = java.time.YearMonth.from(java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault()))
    return history
        .filter { java.time.YearMonth.from(java.time.Instant.ofEpochMilli(it.startedAtMillis).atZone(java.time.ZoneId.systemDefault())) == month }
        .sumOf { workout ->
            workout.exercises.sumOf { log ->
                log.sets.sumOf { set ->
                    val weight = set.weight ?: 0.0
                    val reps = set.reps ?: 0
                    if (weight > 0 && reps > 0) weight * reps else 0.0
                }
            }
        }
}

/** Exercises that no finished workout, template or workout in progress refers to. */
fun unusedExercises(
    exercises: List<Exercise>,
    history: List<WorkoutLog>,
    templates: List<WorkoutTemplate>,
    active: WorkoutLog?
): List<Exercise> {
    val used = HashSet<String>()
    (history + listOfNotNull(active)).forEach { w -> w.exercises.forEach { used += it.exerciseId } }
    templates.forEach { used += it.exerciseIds }
    return exercises.filter { it.id !in used }
}

/** Whether a new exercise with this name starts out time-based: planks and hangs are held, not repped. */
fun looksTimed(name: String): Boolean = Regex("""(?i)\b(planks?|dead hang|wall sit)\b""").containsMatchIn(name)

/** Starting set of exercises, so the database isn't empty on first launch. */
val DEFAULT_EXERCISES: List<Exercise> = listOf(
    "Squat", "Deadlift", "Bench Press", "Overhead Press", "Barbell Row", "Chin-Up",
    "Dip", "Leg Press", "Romanian Deadlift", "Lat Pulldown", "Incline Bench Press",
    "Dumbbell Curl", "Triceps Pushdown", "Leg Extension", "Calf Raise", "Plank"
).map {
    Exercise(id = "builtin_" + it.lowercase().replace(Regex("[^a-z0-9]+"), "_"), name = it, builtIn = true, timed = looksTimed(it))
}

/** A saved exercise list from before planks existed gets one: an existing "Plank" becomes timed, else one is added. */
fun withPlank(exercises: List<Exercise>): List<Exercise> {
    fun isPlank(e: Exercise) = e.name.trim().equals("plank", ignoreCase = true)
    return if (exercises.any(::isPlank)) exercises.map { if (isPlank(it)) it.copy(timed = true) else it }
    else exercises + DEFAULT_EXERCISES.first { it.id == "builtin_plank" }
}
