package com.pedro.heartratewatch.mobile

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min

/** Strength standards differ between men and women, so ranks need to know which to use. */
enum class Sex(val label: String) { MALE("Male"), FEMALE("Female") }

/**
 * What ranks are judged against: who is lifting, and for exercises without a standard of their own
 * which one the user chose to compare them with ([compareTo]: exercise id to standard id, or
 * [StrengthRanks.NOT_RANKED]).
 */
data class Profile(
    val sex: Sex? = null,
    val bodyweightLb: Double? = null,
    val compareTo: Map<String, String> = emptyMap()
) {
    val complete: Boolean get() = sex != null && (bodyweightLb ?: 0.0) > 0.0
}

/** How a lift is measured. */
enum class LiftKind {
    /** Weight on the bar, dumbbell or machine, against bodyweight. */
    WEIGHT,
    /** Chin-ups and dips: bodyweight plus any added weight (negative when assisted), against bodyweight. */
    BODYWEIGHT,
    /** How long it can be held, in seconds. */
    TIME
}

/**
 * One lift's strength standard. [male] and [female] are the five anchor points beginner, novice,
 * intermediate, advanced and elite: an estimated one-rep max as a multiple of bodyweight (for
 * [LiftKind.TIME], seconds). [importance] is how much it counts among the lifts other than squat,
 * bench and deadlift ([main]).
 */
data class Standard(
    val id: String,
    val name: String,
    val kind: LiftKind,
    val male: List<Double>,
    val female: List<Double>,
    val aliases: List<String>,
    val importance: Double = 0.5,
    val main: Boolean = false,
    val perDumbbell: Boolean = false
) {
    fun anchors(sex: Sex): List<Double> = if (sex == Sex.MALE) male else female
}

data class Rank(val name: String, val minScore: Int, val color: Color)

/** Where one exercise stands. [score] is null until it has a standard, a profile and a usable set. */
data class LiftResult(
    val exercise: Exercise,
    val standard: Standard?,
    /** The standard was picked by the user to compare with, rather than being this lift's own. */
    val compared: Boolean,
    val score: Double?,
    /** The set that scored highest. */
    val bestSet: LoggedSet?
) {
    val isMainLift: Boolean get() = standard?.main == true && !compared
    val rank: Rank? get() = score?.let(StrengthRanks::rankFor)
}

/** The overall rank. [score] is null when nothing is ranked yet. */
data class Overall(val score: Double?, val missingMainLifts: List<String>) {
    val rank: Rank? get() = score?.let(StrengthRanks::rankFor)

    /** Not all of squat, bench and deadlift have been logged, so the rank may well move. */
    val provisional: Boolean get() = score != null && missingMainLifts.isNotEmpty()
}

/**
 * Strength ranks. Nothing is stored: every rank is worked out from the workout history and the
 * profile whenever it's shown.
 *
 *  - Each set gets an estimated one-rep max (Epley, counting at most [MAX_REPS] reps), divided by
 *    bodyweight; a timed set is just its seconds. Squat, bench, incline bench and deadlift have the bar added to
 *    the logged weight first (see [barLb]).
 *  - That is scored against the lift's standard: beginner 20, novice 40, intermediate 60,
 *    advanced 80, elite 100, with straight lines between and up to [MAX_SCORE] beyond.
 *  - An exercise's score is its best set ever. The score picks the rank (see [RANKS]).
 *  - Overall: squat, bench and deadlift make up [MAIN_SHARE] of it, every other ranked lift the rest.
 */
object StrengthRanks {

    const val MAX_REPS = 12
    const val MAX_SCORE = 120.0
    const val MAIN_SHARE = 0.7
    const val NOT_RANKED = "none"

    /** Lowest first. Reaching [Rank.minScore] earns the rank. */
    val RANKS = listOf(
        Rank("Rookie", 0, Color(0xFF9E9E9E)),
        Rank("Bronze", 20, Color(0xFFCD7F32)),
        Rank("Silver", 40, Color(0xFFB0BEC5)),
        Rank("Gold", 60, Color(0xFFFFC107)),
        Rank("Platinum", 70, Color(0xFF4DD0E1)),
        Rank("Diamond", 80, Color(0xFF64B5F6)),
        Rank("Master", 90, Color(0xFFBA68C8)),
        Rank("Grandmaster", 100, Color(0xFFEF5350)),
        Rank("Legend", 110, Color(0xFFFF7043))
    )

    // A whisker of slack so a lift worked out to be exactly on a boundary earns that rank.
    private const val SLACK = 1e-6

    fun rankFor(score: Double): Rank = RANKS.last { score + SLACK >= it.minScore }

    fun nextRank(score: Double): Rank? = RANKS.firstOrNull { it.minScore > score + SLACK }

    // ---------------------------------------------------------------- standards

    private fun lift(
        id: String, name: String, male: List<Double>, female: List<Double>, vararg aliases: String,
        kind: LiftKind = LiftKind.WEIGHT, importance: Double = 0.5, main: Boolean = false, perDumbbell: Boolean = false
    ) = Standard(id, name, kind, male, female, aliases.toList(), importance, main, perDumbbell)

    private fun a(beginner: Double, novice: Double, intermediate: Double, advanced: Double, elite: Double) =
        listOf(beginner, novice, intermediate, advanced, elite)

    val STANDARDS: List<Standard> = listOf(
        lift(
            "squat", "Squat", a(0.75, 1.25, 1.5, 2.25, 2.75), a(0.5, 0.75, 1.25, 1.5, 2.0),
            "squat", "back squat", "barbell squat", "barbell back squat", "high bar squat", "low bar squat", main = true
        ),
        lift(
            "bench", "Bench Press", a(0.5, 0.75, 1.25, 1.75, 2.0), a(0.25, 0.5, 0.75, 1.0, 1.5),
            "bench press", "bench", "barbell bench press", "barbell bench", "flat bench press", "flat bench",
            "flat barbell bench press", main = true
        ),
        lift(
            "deadlift", "Deadlift", a(1.0, 1.5, 2.0, 2.5, 3.0), a(0.5, 1.0, 1.25, 1.75, 2.5),
            "deadlift", "barbell deadlift", "conventional deadlift", "sumo deadlift", main = true
        ),
        lift(
            "overhead_press", "Overhead Press", a(0.35, 0.55, 0.8, 1.05, 1.35), a(0.2, 0.35, 0.5, 0.75, 1.0),
            "overhead press", "ohp", "military press", "shoulder press", "barbell shoulder press", "barbell overhead press",
            "standing barbell press", importance = 1.0
        ),
        lift(
            "barbell_row", "Barbell Row", a(0.5, 0.75, 1.0, 1.5, 1.75), a(0.25, 0.4, 0.65, 0.9, 1.2),
            "barbell row", "bent over row", "bent over barbell row", "pendlay row", importance = 1.0
        ),
        lift(
            "incline_bench", "Incline Bench Press", a(0.5, 0.75, 1.0, 1.5, 1.75), a(0.2, 0.4, 0.65, 0.9, 1.2),
            "incline bench press", "incline bench", "incline barbell bench press", "incline barbell press", importance = 1.0
        ),
        lift(
            "romanian_deadlift", "Romanian Deadlift", a(0.75, 1.0, 1.5, 2.0, 2.75), a(0.5, 0.75, 1.0, 1.5, 1.75),
            "romanian deadlift", "rdl", "barbell romanian deadlift", importance = 1.0
        ),
        lift(
            "front_squat", "Front Squat", a(0.6, 1.0, 1.25, 1.75, 2.25), a(0.4, 0.6, 1.0, 1.25, 1.6),
            "front squat", "barbell front squat", importance = 1.0
        ),
        lift(
            "chin_up", "Chin-Up / Pull-Up", a(0.85, 1.05, 1.25, 1.5, 1.75), a(0.65, 0.85, 1.0, 1.2, 1.45),
            "chin up", "chinup", "pull up", "pullup", "assisted chin up", "assisted pull up",
            "wide pull up", "wide pullup", "wide grip pull up", "wide grip pullup",
            kind = LiftKind.BODYWEIGHT, importance = 1.0
        ),
        lift(
            "dip", "Dip", a(0.9, 1.1, 1.4, 1.75, 2.1), a(0.65, 0.85, 1.05, 1.35, 1.65),
            "dip", "assisted dip", "tricep dip", "triceps dip", "chest dip", "weighted dip",
            kind = LiftKind.BODYWEIGHT, importance = 1.0
        ),
        lift(
            "dumbbell_bench", "Dumbbell Bench Press", a(0.2, 0.35, 0.5, 0.7, 0.9), a(0.1, 0.2, 0.3, 0.45, 0.6),
            "dumbbell bench press", "dumbbell bench", "dumbbell press", "flat dumbbell press", importance = 1.0, perDumbbell = true
        ),
        lift(
            "incline_dumbbell", "Incline Dumbbell Press", a(0.2, 0.3, 0.45, 0.65, 0.85), a(0.1, 0.15, 0.25, 0.4, 0.55),
            "incline dumbbell press", "incline dumbbell bench press", "dumbbell incline press",
            "dumbbell incline bench press", "incline dumbbell bench", perDumbbell = true
        ),
        lift(
            "dumbbell_shoulder", "Dumbbell Shoulder Press", a(0.15, 0.25, 0.35, 0.5, 0.65), a(0.05, 0.15, 0.2, 0.3, 0.45),
            "dumbbell shoulder press", "seated dumbbell shoulder press", "dumbbell overhead press", "seated dumbbell press",
            "dumbbell military press", perDumbbell = true
        ),
        lift(
            "dumbbell_row", "Dumbbell Row", a(0.2, 0.35, 0.5, 0.75, 1.0), a(0.1, 0.2, 0.35, 0.5, 0.65),
            "dumbbell row", "one arm dumbbell row", "single arm dumbbell row", perDumbbell = true
        ),
        lift(
            "dumbbell_curl", "Dumbbell Curl", a(0.1, 0.2, 0.3, 0.45, 0.6), a(0.05, 0.1, 0.2, 0.3, 0.4),
            "dumbbell curl", "dumbbell bicep curl", "dumbbell supinated curl", "dumbbell suppinated curl", "hammer curl",
            "dumbbell hammer curl", perDumbbell = true
        ),
        lift(
            "dumbbell_fly", "Dumbbell Fly", a(0.1, 0.2, 0.35, 0.5, 0.65), a(0.05, 0.1, 0.2, 0.3, 0.4),
            "dumbbell fly", "dumbbell flye", "fly", "flye", perDumbbell = true
        ),
        lift(
            "lateral_raise", "Lateral Raise", a(0.05, 0.1, 0.2, 0.3, 0.45), a(0.03, 0.07, 0.12, 0.2, 0.3),
            "lateral raise", "dumbbell lateral raise", "side raise", "side lateral raise", perDumbbell = true
        ),
        lift(
            "barbell_curl", "Barbell Curl", a(0.2, 0.4, 0.6, 0.85, 1.15), a(0.1, 0.2, 0.4, 0.6, 0.85),
            "barbell curl", "bicep curl", "curl", "ez bar curl"
        ),
        lift(
            "triceps_pushdown", "Triceps Pushdown", a(0.25, 0.5, 0.75, 1.0, 1.5), a(0.15, 0.3, 0.45, 0.7, 1.0),
            "triceps pushdown", "tricep pushdown", "cable pushdown", "pushdown", "rope pushdown"
        ),
        lift(
            "lat_pulldown", "Lat Pulldown", a(0.5, 0.75, 1.0, 1.5, 1.75), a(0.3, 0.45, 0.7, 0.95, 1.3),
            "lat pulldown", "pulldown", "reverse lat pulldown", "reverse grip lat pulldown"
        ),
        lift(
            "cable_row", "Seated Cable Row", a(0.5, 0.75, 1.0, 1.5, 2.0), a(0.3, 0.45, 0.65, 0.95, 1.3),
            "seated row", "cable row", "seated cable row"
        ),
        lift(
            "leg_press", "Leg Press", a(1.0, 1.75, 2.75, 4.0, 5.25), a(0.5, 1.25, 2.0, 3.25, 4.5),
            "leg press"
        ),
        lift(
            "leg_extension", "Leg Extension", a(0.5, 0.75, 1.25, 1.75, 2.5), a(0.25, 0.5, 1.0, 1.25, 1.75),
            "leg extension"
        ),
        lift(
            "leg_curl", "Leg Curl", a(0.4, 0.6, 0.9, 1.25, 1.65), a(0.25, 0.4, 0.65, 0.9, 1.2),
            "leg curl", "lying leg curl", "seated leg curl", "hamstring curl"
        ),
        lift(
            "calf_raise", "Calf Raise", a(0.5, 1.0, 1.5, 2.25, 3.25), a(0.25, 0.5, 1.0, 1.5, 2.25),
            "calf raise", "standing calf raise", "seated calf raise"
        ),
        lift(
            "hip_thrust", "Hip Thrust", a(0.75, 1.25, 1.75, 2.5, 3.25), a(0.5, 1.0, 1.5, 2.25, 3.0),
            "hip thrust", "barbell hip thrust"
        ),
        lift(
            "standing_leg_curl", "Standing Leg Curl", a(0.2, 0.3, 0.45, 0.65, 0.85), a(0.15, 0.2, 0.35, 0.5, 0.65),
            "standing leg curl", "single leg curl"
        ),
        lift(
            "chest_press", "Chest Press", a(0.5, 0.75, 1.25, 1.75, 2.25), a(0.2, 0.4, 0.65, 1.0, 1.4),
            "chest press", "machine chest press", "seated chest press", importance = 1.0
        ),
        // Judged on the whole weight moved, as on a machine, not per dumbbell.
        lift(
            "chest_supported_row", "Chest Supported Row", a(0.5, 0.8, 1.15, 1.55, 2.0), a(0.25, 0.45, 0.7, 1.0, 1.35),
            "chest supported row", "chest supported dumbbell row", "machine row", importance = 1.0
        ),
        // One weight for both hands.
        lift(
            "skull_crusher", "Skull Crusher", a(0.15, 0.3, 0.45, 0.65, 0.9), a(0.1, 0.15, 0.3, 0.45, 0.6),
            "skull crusher", "skullcrusher", "dumbbell skull crusher", "lying triceps extension"
        ),
        lift(
            "face_pull", "Face Pull", a(0.15, 0.3, 0.5, 0.75, 1.0), a(0.1, 0.2, 0.3, 0.45, 0.65),
            "face pull", "seated face pull", "standing face pull", "cable face pull"
        ),
        // The next two go by the extra weight held.
        lift(
            "back_extension", "Back Extension", a(0.1, 0.25, 0.5, 0.75, 1.05), a(0.05, 0.15, 0.35, 0.55, 0.8),
            "back extension", "weighted back extension", "hyperextension"
        ),
        lift(
            "situp", "Weighted Sit-Up", a(0.05, 0.15, 0.3, 0.5, 0.75), a(0.03, 0.1, 0.2, 0.35, 0.55),
            "situp", "sit up", "weighted situp", "weighted sit up"
        ),
        lift(
            "single_leg_hip_thrust", "Single Leg Hip Thrust", a(0.15, 0.3, 0.55, 0.85, 1.2), a(0.1, 0.25, 0.45, 0.7, 1.0),
            "single leg hip thrust", "single leg dumbbell hip thrust"
        ),
        lift(
            "shrug", "Shrug", a(0.5, 1.0, 1.5, 2.0, 2.75), a(0.3, 0.5, 0.85, 1.25, 1.75),
            "shrug", "barbell shrug"
        ),
        lift(
            "plank", "Plank", a(20.0, 45.0, 90.0, 180.0, 300.0), a(20.0, 45.0, 90.0, 180.0, 300.0),
            "plank", "front plank", "forearm plank", "elbow plank", kind = LiftKind.TIME
        )
    )

    fun standard(id: String): Standard? = STANDARDS.firstOrNull { it.id == id }

    private val PLURALS = mapOf(
        "squats" to "squat", "deadlifts" to "deadlift", "curls" to "curl", "rows" to "row", "raises" to "raise",
        "dips" to "dip", "ups" to "up", "extensions" to "extension", "pushdowns" to "pushdown",
        "pulldowns" to "pulldown", "planks" to "plank", "shrugs" to "shrug", "thrusts" to "thrust",
        "flies" to "fly", "flys" to "fly", "flyes" to "flye", "presses" to "press", "pullups" to "pullup",
        "chinups" to "chinup", "pulls" to "pull", "crushers" to "crusher", "situps" to "situp",
        "hyperextensions" to "hyperextension", "db" to "dumbbell", "bb" to "barbell", "dumbell" to "dumbbell"
    )

    /** "DB Bicep-Curls" -> "dumbbell bicep curl", so names match however they were typed. */
    internal fun normalize(name: String): String =
        name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
            .joinToString(" ") { PLURALS[it] ?: it }
            .replace("pull down", "pulldown").replace("push down", "pushdown")

    private val byAlias: Map<String, Standard> = STANDARDS.flatMap { s -> s.aliases.map { it to s } }.toMap()

    /** The standard that is this exercise's own, going by its name; null if it has none. */
    fun ownStandard(exercise: Exercise): Standard? =
        byAlias[normalize(exercise.name)]?.takeIf { (it.kind == LiftKind.TIME) == exercise.timed }

    /** The standards an exercise can be compared with: timed ones for timed exercises, lifts for the rest. */
    fun comparable(exercise: Exercise): List<Standard> =
        STANDARDS.filter { (it.kind == LiftKind.TIME) == exercise.timed }

    /** The standard to rank [exercise] by (the user's choice first), and whether it was the user's choice. */
    fun standardFor(exercise: Exercise, profile: Profile): Pair<Standard?, Boolean> {
        val chosen = profile.compareTo[exercise.id] ?: return ownStandard(exercise) to false
        val standard = comparable(exercise).firstOrNull { it.id == chosen }
        return standard to (standard != null && standard != ownStandard(exercise))
    }

    // ---------------------------------------------------------------- scoring

    /** The score of [value] (a bodyweight multiple, or seconds) against five anchor points. */
    fun score(value: Double, anchors: List<Double>): Double {
        if (value <= 0.0) return 0.0
        if (value < anchors[0]) return 20.0 * value / anchors[0]
        for (i in 0 until anchors.lastIndex) {
            if (value < anchors[i + 1]) return 20.0 * (i + 1) + 20.0 * (value - anchors[i]) / (anchors[i + 1] - anchors[i])
        }
        val step = anchors[4] - anchors[3]
        return min(MAX_SCORE, 100.0 + 20.0 * (value - anchors[4]) / step)
    }

    /** The inverse of [score]: what it takes to score [score]. */
    fun valueFor(score: Double, anchors: List<Double>): Double {
        if (score <= 20.0) return anchors[0] * max(0.0, score) / 20.0
        if (score >= 100.0) return anchors[4] + (anchors[4] - anchors[3]) * (score - 100.0) / 20.0
        val i = min(3, ((score - 20.0) / 20.0).toInt())
        return anchors[i] + (anchors[i + 1] - anchors[i]) * (score - 20.0 * (i + 1)) / 20.0
    }

    private fun repsFactor(reps: Int): Double = epley(1.0, min(reps, MAX_REPS))

    /** The estimated one-rep max in lb of the load moved in [set] (bodyweight included for chin-ups and dips), or null. */
    fun oneRepMaxLb(set: LoggedSet, kind: LiftKind, bodyweightLb: Double): Double? {
        val reps = set.reps?.takeIf { it > 0 } ?: return null
        val load = when (kind) {
            LiftKind.WEIGHT -> set.weight ?: return null
            // No weight written down means just bodyweight.
            LiftKind.BODYWEIGHT -> bodyweightLb + (set.weight ?: 0.0)
            LiftKind.TIME -> return null
        }
        return if (load > 0.0) load * repsFactor(reps) else null
    }

    /** The score one set earns, or null if the set (or the profile) can't be ranked. */
    fun setScore(set: LoggedSet, standard: Standard, profile: Profile): Double? {
        val sex = profile.sex ?: return null
        if (standard.kind == LiftKind.TIME) {
            val seconds = set.seconds?.takeIf { it > 0 } ?: return null
            return score(seconds.toDouble(), standard.anchors(sex))
        }
        val bodyweight = profile.bodyweightLb?.takeIf { it > 0 } ?: return null
        val max = oneRepMaxLb(set, standard.kind, bodyweight) ?: return null
        return score(max / bodyweight, standard.anchors(sex))
    }

    /**
     * The weight in lb to lift for [reps] reps to earn [rank] (for chin-ups and dips the weight
     * added to bodyweight, negative meaning assistance). Not for timed lifts: see [secondsFor].
     */
    fun weightFor(rank: Rank, standard: Standard, profile: Profile, reps: Int): Double? {
        val sex = profile.sex ?: return null
        val bodyweight = profile.bodyweightLb?.takeIf { it > 0 } ?: return null
        val load = valueFor(rank.minScore.toDouble(), standard.anchors(sex)) * bodyweight / repsFactor(max(1, reps))
        return if (standard.kind == LiftKind.BODYWEIGHT) load - bodyweight else load
    }

    /** The seconds to hold a timed lift to earn [rank]. */
    fun secondsFor(rank: Rank, standard: Standard, sex: Sex): Int =
        kotlin.math.ceil(valueFor(rank.minScore.toDouble(), standard.anchors(sex)) - SLACK).toInt()

    // ---------------------------------------------------------------- results

    /**
     * Where every exercise stands: those in the database, any others in the history, and always
     * squat, bench and deadlift.
     */
    fun results(exercises: List<Exercise>, history: List<WorkoutLog>, profile: Profile): List<LiftResult> {
        val all = LinkedHashMap<String, Exercise>()
        exercises.forEach { all[it.id] = it }
        history.forEach { workout ->
            workout.exercises.forEach { log ->
                if (log.exerciseId !in all) all[log.exerciseId] = Exercise(log.exerciseId, log.exerciseName, timed = log.timed)
            }
        }
        STANDARDS.filter { it.main }.forEach { main ->
            if (all.values.none { ownStandard(it) == main }) {
                DEFAULT_EXERCISES.first { ownStandard(it) == main }.let { all[it.id] = it }
            }
        }
        val sets = history.flatMap { it.exercises }.groupBy({ it.exerciseId }, { it.sets })
        return all.values.map { exercise ->
            val (standard, compared) = standardFor(exercise, profile)
            val bar = barLb(exercise.name)
            val best = if (standard == null) null else {
                sets[exercise.id].orEmpty().flatten()
                    .mapNotNull { set -> setScore(set.withBar(bar), standard, profile)?.let { set to it } }
                    .maxByOrNull { it.second }
            }
            LiftResult(exercise, standard, compared, best?.second, best?.first)
        }
    }

    fun overall(results: List<LiftResult>): Overall {
        val ranked = results.filter { it.score != null }
        // Two names for the same lift ("Bench" and "Bench Press") count once, at the better score.
        val main = ranked.filter { it.isMainLift }.groupBy { it.standard!!.id }.mapValues { (_, same) -> same.maxOf { it.score!! } }
        val others = ranked.filterNot { it.isMainLift }
            // An exercise only compared with a standard counts on its own, as a minor lift.
            .groupBy { if (it.compared) "exercise:" + it.exercise.id else it.standard!!.id }
            .values.map { same ->
                same.maxOf { it.score!! } to (if (same.first().compared) 0.5 else same.first().standard!!.importance)
            }
        val mainAverage = main.values.takeIf { it.isNotEmpty() }?.average()
        val othersAverage = others.takeIf { it.isNotEmpty() }
            ?.let { list -> list.sumOf { it.first * it.second } / list.sumOf { it.second } }
        val score = when {
            mainAverage != null && othersAverage != null -> MAIN_SHARE * mainAverage + (1 - MAIN_SHARE) * othersAverage
            else -> mainAverage ?: othersAverage
        }
        val missing = STANDARDS.filter { it.main && it.id !in main }.map { it.name }
        return Overall(score, missing)
    }
}
