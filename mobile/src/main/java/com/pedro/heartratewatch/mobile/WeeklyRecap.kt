package com.pedro.heartratewatch.mobile

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One calendar week (Monday to Sunday) of stretches and workouts, worked out from what's saved. */
data class WeekSummary(
    val start: LocalDate,
    val activeDays: Int,
    val stretchDays: Int,
    val workouts: Int,
    val sets: Int,
    val liftedLb: Double,
    /** Time spent in sets of timed exercises (planks). */
    val holdSeconds: Int,
    val records: List<RecordEvent>
) {
    val end: LocalDate get() = start.plusDays(6)
}

object WeeklyRecap {

    fun mondayOf(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    fun summarize(
        stretchDays: Set<LocalDate>,
        workouts: List<WorkoutLog>,
        records: List<RecordEvent>,
        weekStart: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): WeekSummary {
        fun dayOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        fun inWeek(day: LocalDate) = !day.isBefore(weekStart) && day.isBefore(weekStart.plusDays(7))
        val stretched = stretchDays.filter(::inWeek)
        val weekWorkouts = workouts.filter { inWeek(dayOf(it.startedAtMillis)) }

        val days = (stretched + weekWorkouts.map { dayOf(it.startedAtMillis) }).distinct().size
        val sets = weekWorkouts.flatMap { it.exercises }.flatMap { it.sets }
            .filter { (it.reps ?: 0) > 0 || (it.seconds ?: 0) > 0 }
        return WeekSummary(
            start = weekStart,
            activeDays = days,
            stretchDays = stretched.size,
            workouts = weekWorkouts.count { w -> w.exercises.any { e -> e.sets.any { (it.reps ?: 0) > 0 || (it.seconds ?: 0) > 0 } } },
            sets = sets.size,
            liftedLb = sets.sumOf { s -> val w = s.weight ?: 0.0; if (w > 0) w * (s.reps ?: 0) else 0.0 },
            holdSeconds = sets.sumOf { it.seconds ?: 0 },
            records = records.filter { inWeek(dayOf(it.timeMillis)) }
        )
    }
}
