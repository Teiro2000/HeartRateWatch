package com.pedro.heartratewatch.mobile

import java.util.Locale

/**
 * One workout as plain text, in the same notepad style as the original log: the workout's number,
 * then a line per exercise like `Squat 3*5 135lbs - felt good`. Equal consecutive sets are
 * collapsed (`3*5 135lbs`), assisted weights are negative (`-30lbs`), and anything after ` - ` is
 * the note.
 */
object WorkoutText {

    fun format(workout: WorkoutLog, number: Int, unit: WeightUnit): String {
        val lines = mutableListOf(number.toString())
        for (log in workout.exercises) {
            lines += exerciseLine(log, unit)
        }
        if (workout.note.isNotBlank()) lines += "Workout note: ${workout.note.trim()}"
        return lines.joinToString("\n")
    }

    internal fun exerciseLine(log: ExerciseLog, unit: WeightUnit): String {
        val groups = mutableListOf<Pair<LoggedSet, Int>>()   // a set, and how many like it in a row
        for (set in log.sets) {
            val last = groups.lastOrNull()
            if (last != null && last.first.copy(id = set.id) == set) {
                groups[groups.lastIndex] = last.copy(second = last.second + 1)
            } else {
                groups += set to 1
            }
        }
        val sets = groups.joinToString(" ") { (set, count) ->
            val shape = "$count*${amount(set)}"
            set.weight?.let { "$shape ${weightText(it, unit)}" } ?: shape
        }
        val note = commentOf(log)
        return buildString {
            append(log.exerciseName)
            if (sets.isNotEmpty()) append(' ').append(sets)
            if (note.isNotEmpty()) append(" - ").append(note)
        }
    }

    /**
     * A short recap of the sets for the "last time" line: sets with the same weight and reps are
     * counted together and listed lightest first, e.g. `40lbs 1x12, 50lbs 2x12`. Empty sets are skipped.
     * With a [barLb] left out of the log, each weight is followed by `(95lbs with bar)`.
     */
    fun summarize(sets: List<LoggedSet>, unit: WeightUnit, barLb: Double = 0.0): String =
        sets.filter { it.hasData }
            .groupBy { it.weight to amount(it) }
            .entries
            .sortedBy { it.key.first ?: Double.NEGATIVE_INFINITY }
            .joinToString(", ") { (key, group) ->
                val shape = "${group.size}x${key.second}"
                key.first?.let { weight ->
                    val total = if (barLb > 0) " (${weightText(weight + barLb, unit)} with bar)" else ""
                    "${weightText(weight, unit)}$total $shape"
                } ?: shape
            }
            .ifEmpty { "no sets logged" }

    /** What was done in a set: the time it was held, or its reps. */
    private fun amount(set: LoggedSet): String = set.seconds?.let(::formatSeconds) ?: set.reps?.toString() ?: "?"

    private fun weightText(weightLb: Double, unit: WeightUnit): String =
        String.format(Locale.US, "%.2f", unit.fromLb(weightLb)).trimEnd('0').trimEnd('.') +
            (if (unit == WeightUnit.LB) "lbs" else unit.symbol)   // "lbs", as written in the original log

    /** The note, plus the intensity as a word if the note doesn't already say it. */
    private fun commentOf(log: ExerciseLog): String {
        val note = log.note.trim()
        val word = log.intensity?.label?.lowercase() ?: return note
        return when {
            note.isEmpty() -> word
            note.contains(word, ignoreCase = true) -> note
            else -> "$note, $word"
        }
    }
}
