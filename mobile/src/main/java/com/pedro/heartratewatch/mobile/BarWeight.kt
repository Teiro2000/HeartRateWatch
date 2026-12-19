package com.pedro.heartratewatch.mobile

/**
 * Squat, bench press, incline bench press and deadlift are logged as the plates alone, without the bar. What's stored
 * stays as typed; the bar is added wherever a weight is judged or added up, and shown next to the
 * logged weight.
 */
const val BAR_LB = 45.0

/** The bar to add to an exercise's logged weights: [BAR_LB] for squat, bench, incline bench and deadlift, else 0. */
fun barLb(exerciseName: String): Double {
    val standard = StrengthRanks.ownStandard(Exercise("", exerciseName))
    return if (standard?.main == true || standard?.id == "incline_bench") BAR_LB else 0.0
}

/** The set with the weight actually moved: the logged one plus [barLb]. A blank weight stays blank. */
fun LoggedSet.withBar(barLb: Double): LoggedSet = if (barLb == 0.0) this else copy(weight = weight?.plus(barLb))

/** "110 lb", or when the bar was left out "110 lb (155 lb with bar)". */
internal fun formatLoad(weightLb: Double, barLb: Double, unit: WeightUnit): String {
    val logged = "${formatWeight(unit.fromLb(weightLb))} ${unit.symbol}"
    return if (barLb == 0.0) logged else "$logged (${withBarText(weightLb, barLb, unit)})"
}

/** "155 lb with bar", from the logged weight. */
internal fun withBarText(weightLb: Double, barLb: Double, unit: WeightUnit): String =
    "${formatWeight(unit.fromLb(weightLb + barLb))} ${unit.symbol} with bar"
