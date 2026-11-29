package com.pedro.heartratewatch.mobile

/**
 * The text form of the cardio history: one comma-separated line per session. It is both how History
 * is saved and what Export writes (with [HEADER] on top). Pure, so it can be tested.
 *
 * Older files and saved histories had three heart rate columns after the duration (11, 13 or 14
 * columns in all). They are still read, and those three numbers are dropped.
 */
object RunCsv {

    /** Header row for exported CSV files -- also documents the column order. */
    const val HEADER = "started_at_millis,duration_seconds,distance_meters,avg_pace_sec_per_km," +
        "best_1km_seconds,best_5km_seconds,best_10km_seconds,activity_type,pack_weight_lb,stopped_seconds,reached_target"

    private const val COLUMNS = 11
    private const val ACTIVITY_COLUMN = 7
    private val OLD_COLUMN_COUNTS = setOf(11, 13, 14)
    private const val OLD_FIRST_HEART_RATE_COLUMN = 2
    private const val OLD_HEART_RATE_COLUMNS = 3

    fun serialize(runs: List<RunSummary>): String = runs.joinToString("\n") {
        "${it.startedAtMillis},${it.durationSeconds},${it.distanceMeters},${it.avgPaceSecPerKm ?: -1}," +
            "${it.best1kmSeconds ?: -1},${it.best5kmSeconds ?: -1},${it.best10kmSeconds ?: -1}," +
            "${it.activityType.name},${it.packWeightLb},${it.stoppedSeconds},${it.reachedTarget}"
    }

    /** Reads saved or exported text; the header line is ignored, and so is any line that isn't a session. */
    fun parse(text: String?): List<RunSummary> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lineSequence().mapNotNull(::parseLine).toList()
    }

    private fun parseLine(line: String): RunSummary? {
        if (line.isBlank() || line.startsWith("started_at_millis")) return null
        val parts = line.trim().split(",")
        // An old line can also have 11 columns, but has a number where a current one names the activity.
        val current = parts.size == COLUMNS && parts[ACTIVITY_COLUMN].toIntOrNull() == null
        val fields = when {
            current -> parts
            parts.size in OLD_COLUMN_COUNTS ->
                parts.take(OLD_FIRST_HEART_RATE_COLUMN) + parts.drop(OLD_FIRST_HEART_RATE_COLUMN + OLD_HEART_RATE_COLUMNS)
            else -> return null
        }
        return runCatching {
            RunSummary(
                startedAtMillis = fields[0].toLong(),
                durationSeconds = fields[1].toInt(),
                distanceMeters = fields[2].toFloat(),
                avgPaceSecPerKm = fields[3].toInt().takeIf { it > 0 },
                best1kmSeconds = fields[4].toInt().takeIf { it > 0 },
                best5kmSeconds = fields[5].toInt().takeIf { it > 0 },
                best10kmSeconds = fields[6].toInt().takeIf { it > 0 },
                activityType = runCatching { ActivityType.valueOf(fields[ACTIVITY_COLUMN]) }.getOrDefault(ActivityType.RUN),
                packWeightLb = fields.getOrNull(8)?.toFloatOrNull() ?: 0f,
                stoppedSeconds = fields.getOrNull(9)?.toIntOrNull() ?: 0,
                reachedTarget = fields.getOrNull(10) == "true"
            )
        }.getOrNull()
    }
}
