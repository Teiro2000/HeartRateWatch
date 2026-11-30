package com.pedro.heartratewatch.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.floor

/** Strength ranks: the overall one, each exercise's, and a rank calculator for any of them. */
class RankActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val openOn = intent.getStringExtra(EXTRA_EXERCISE_ID)
        setContent { PipBoyTheme { RankApp(openOn) } }
    }

    companion object {
        private const val EXTRA_EXERCISE_ID = "exercise_id"

        /** Opens the ranks, or straight onto one exercise's calculator. */
        fun intent(context: Context, exerciseId: String? = null): Intent =
            Intent(context, RankActivity::class.java).apply { exerciseId?.let { putExtra(EXTRA_EXERCISE_ID, it) } }
    }
}

/** Everything ranks are worked out from; null until it has all loaded. */
internal data class RankData(val results: List<LiftResult>, val profile: Profile, val unit: WeightUnit) {
    val overall: Overall get() = StrengthRanks.overall(results)
}

@Composable
internal fun rememberRankData(context: Context): RankData? {
    val app = context.applicationContext
    val workoutRepository = remember { WorkoutRepository(app) }
    val exercises by remember { workoutRepository.exercisesFlow }.collectAsStateWithLifecycle(initialValue = null)
    val history by remember { workoutRepository.historyFlow }.collectAsStateWithLifecycle(initialValue = null)
    val unit by remember { workoutRepository.weightUnitFlow }.collectAsStateWithLifecycle(initialValue = null)
    val profile by remember { ProfileRepository(app).profileFlow }.collectAsStateWithLifecycle(initialValue = null)
    val loadedExercises = exercises ?: return null
    val loadedHistory = history ?: return null
    val loadedProfile = profile ?: return null
    val loadedUnit = unit ?: return null
    return remember(loadedExercises, loadedHistory, loadedProfile, loadedUnit) {
        RankData(StrengthRanks.results(loadedExercises, loadedHistory, loadedProfile), loadedProfile, loadedUnit)
    }
}

/** The overall rank with the way to the next one; tapping it on the main menu opens the ranks. */
@Composable
internal fun OverallSummary(data: RankData?, onClick: (() -> Unit)? = null) {
    val overall = data?.overall
    Column(
        modifier = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val rank = overall?.rank
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Strength rank", style = MaterialTheme.typography.titleMedium)
            Text(
                rank?.name ?: "Unranked",
                style = MaterialTheme.typography.titleMedium,
                color = rank?.color ?: MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ScoreBar(overall?.score)
        Text(
            when {
                data == null -> ""
                !data.profile.complete -> "Enter your bodyweight to get ranked"
                overall?.score == null -> "Log a lift to get ranked"
                else -> toNext(overall.score) + if (overall.provisional) "  (provisional)" else ""
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Progress through the current rank towards the next. */
@Composable
private fun ScoreBar(score: Double?) {
    val fraction = if (score == null) 0f else {
        val rank = StrengthRanks.rankFor(score)
        val next = StrengthRanks.nextRank(score)
        if (next == null) 1f else ((score - rank.minScore) / (next.minScore - rank.minScore)).toFloat().coerceIn(0f, 1f)
    }
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(8.dp),
        color = score?.let { StrengthRanks.rankFor(it).color } ?: MaterialTheme.colorScheme.primary
    )
}

private fun toNext(score: Double): String {
    val next = StrengthRanks.nextRank(score) ?: return "Score ${shown(score)}, the top rank"
    return "Score ${shown(score)}, ${next.name} at ${next.minScore}"
}

/** Rounded down, so a score never reads as having reached a rank it hasn't. */
private fun shown(score: Double): Int = floor(score + 1e-6).toInt()

@Composable
private fun RankApp(openOn: String?) {
    val context = LocalContext.current
    val data = rememberRankData(context)
    var selected by rememberSaveable { mutableStateOf(openOn) }
    val systemBack = rememberSystemBack()
    // Opened straight onto a calculator, Back leaves; reached from the list, it returns there.
    val inCalculator = selected != null && openOn == null
    BackHandler(enabled = inCalculator) { selected = null }

    Scaffold { innerPadding ->
        key(selected) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val chosen = data?.results?.firstOrNull { it.exercise.id == selected }
                Column(modifier = Modifier.fillMaxWidth()) {
                    NavButtons(
                        onBack = if (inCalculator) ({ selected = null }) else systemBack,
                        onMainMenu = { goToMainMenu(context) }
                    )
                    Text(
                        chosen?.exercise?.name ?: "Strength Rank",
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )
                }
                when {
                    data == null -> {}
                    chosen != null -> Calculator(data, chosen)
                    else -> RankList(data) { selected = it }
                }
                Text("", modifier = Modifier.padding(bottom = 16.dp))
            }
        }
    }
}

@Composable
private fun ColumnScope.RankList(data: RankData, onOpen: (String) -> Unit) {
    val overall = data.overall
    val rank = overall.rank
    Text(
        rank?.name ?: "Unranked",
        style = MaterialTheme.typography.headlineMedium,
        color = rank?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    OverallSummary(data)
    if (overall.provisional) {
        Text(
            "Provisional until you've logged ${overall.missingMainLifts.joinToString(" and ")}.",
            style = MaterialTheme.typography.bodySmall
        )
    }
    ProfileEditor(data)
    HorizontalDivider()

    Text("Squat, bench and deadlift", style = MaterialTheme.typography.titleMedium)
    data.results.filter { it.isMainLift }.sortedBy { r -> StrengthRanks.STANDARDS.indexOf(r.standard) }
        .forEach { LiftRow(it, data, onOpen) }
    Text("Other exercises", style = MaterialTheme.typography.titleMedium)
    data.results.filterNot { it.isMainLift }
        .sortedWith(compareByDescending<LiftResult> { it.score ?: -1.0 }.thenBy { it.exercise.name.lowercase() })
        .forEach { LiftRow(it, data, onOpen) }
    HorizontalDivider()

    Text("How ranks work", style = MaterialTheme.typography.titleMedium)
    Text(
        "Each exercise is ranked by your best set ever: its estimated one-rep max (sets over ${StrengthRanks.MAX_REPS} reps " +
            "count as ${StrengthRanks.MAX_REPS}) compared with your bodyweight, or for planks the time held. " +
            "Squat, bench and deadlift make up ${(StrengthRanks.MAIN_SHARE * 100).toInt()}% of your overall rank, " +
            "everything else the rest. Type squat, bench and deadlift without the " +
            "${formatWeight(data.unit.fromLb(BAR_LB))} ${data.unit.symbol} bar; it's added for you. " +
            "The standards are approximate, especially for machines.",
        style = MaterialTheme.typography.bodySmall
    )
    StrengthRanks.RANKS.forEach { r ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(r.name, color = r.color)
            Text("Score ${r.minScore}+", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LiftRow(result: LiftResult, data: RankData, onOpen: (String) -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth().clickable { onOpen(result.exercise.id) }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(result.exercise.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    result.bestSet?.let { "Best: ${describe(it, result.standard, data.unit, barLb(result.exercise.name))}" }
                        ?: if (result.standard == null) "Tap to pick what to compare it with" else "Calculator",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val rank = result.rank
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    rank?.name ?: "--",
                    style = MaterialTheme.typography.titleSmall,
                    color = rank?.color ?: MaterialTheme.colorScheme.onSurfaceVariant
                )
                result.score?.let { Text("${shown(it)}", style = MaterialTheme.typography.labelSmall) }
            }
            Text(">", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Bodyweight and sex, which every rank is judged against. */
@Composable
private fun ProfileEditor(data: RankData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { ProfileRepository(context.applicationContext) }
    // Local text so half-typed values survive; re-read when the unit changes.
    var text by remember(data.unit) { mutableStateOf(data.profile.bodyweightLb?.let { trimmed(data.unit.fromLb(it)) } ?: "") }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("About you", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (!data.profile.complete) {
                Text("Ranks need your bodyweight and which standards to use.", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { typed ->
                        text = decimalText(typed, allowNegative = false)
                        val lb = text.toDoubleOrNull()?.takeIf { it > 0 }?.let(data.unit::toLb)
                        scope.launch { repository.setBodyweight(lb) }
                    },
                    label = { Text("Bodyweight (${data.unit.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Sex.entries.forEach { option ->
                    if (option == data.profile.sex) {
                        Button(onClick = {}) { Text(option.label) }
                    } else {
                        OutlinedButton(onClick = { scope.launch { repository.setSex(option) } }) { Text(option.label) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Calculator(data: RankData, result: LiftResult) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { ProfileRepository(context.applicationContext) }
    val exercise = result.exercise
    val standard = result.standard
    val unit = data.unit
    val bar = barLb(exercise.name)

    result.rank?.let { rank ->
        Text(
            "Your rank: ${rank.name} (${shown(result.score!!)})",
            style = MaterialTheme.typography.titleLarge,
            color = rank.color,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        result.bestSet?.let {
            Text(
                "From your best set: ${describe(it, standard, unit, bar)}",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // What it's judged against: its own standard, or one picked here.
    var menuOpen by remember { mutableStateOf(false) }
    val own = StrengthRanks.ownStandard(exercise)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Compared as", modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { menuOpen = true }) { Text((standard?.name ?: "Not ranked") + "  v") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                fun choose(id: String?) {
                    menuOpen = false
                    scope.launch { repository.setComparison(exercise.id, id) }
                }
                if (own != null) DropdownMenuItem(text = { Text("${own.name} (its own)") }, onClick = { choose(null) })
                DropdownMenuItem(
                    text = { Text("Not ranked") },
                    onClick = { choose(if (own == null) null else StrengthRanks.NOT_RANKED) }
                )
                StrengthRanks.comparable(exercise).filter { it != own }.forEach { option ->
                    DropdownMenuItem(text = { Text(option.name) }, onClick = { choose(option.id) })
                }
            }
        }
    }
    if (standard == null) {
        Text(
            if (own != null) "This exercise is left out of your rank. Pick a standard above to rank it again."
            else "There's no standard for this exercise. Pick the closest one above to rank it; it then counts as a minor lift.",
            style = MaterialTheme.typography.bodySmall
        )
        return
    }
    ProfileEditor(data)
    val sex = data.profile.sex
    if (!data.profile.complete || sex == null) return
    HorizontalDivider()

    Text("Rank calculator", style = MaterialTheme.typography.titleMedium)
    val timed = standard.kind == LiftKind.TIME
    var weightText by remember(unit, standard.id) {
        mutableStateOf(result.bestSet?.weight?.let { trimmed(unit.fromLb(it)) } ?: "")
    }
    var repsText by remember(standard.id) { mutableStateOf(result.bestSet?.reps?.toString() ?: "5") }
    var secondsText by remember(standard.id) { mutableStateOf(result.bestSet?.seconds?.toString() ?: "") }
    if (timed) {
        OutlinedTextField(
            value = secondsText,
            onValueChange = { typed -> secondsText = typed.filter { it.isDigit() } },
            label = { Text("Seconds held") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = decimalText(it, allowNegative = standard.kind == LiftKind.BODYWEIGHT) },
                label = {
                    val name = when {
                        standard.kind == LiftKind.BODYWEIGHT -> "Added weight"
                        standard.perDumbbell -> "Per dumbbell"
                        bar > 0 -> "Without bar"
                        else -> "Weight"
                    }
                    Text("$name (${unit.symbol})")
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            Text("x")
            OutlinedTextField(
                value = repsText,
                onValueChange = { typed -> repsText = typed.filter { it.isDigit() } },
                label = { Text("Reps") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
        if (standard.kind == LiftKind.BODYWEIGHT) {
            Text("Leave empty for bodyweight only; use a negative number for assistance.", style = MaterialTheme.typography.bodySmall)
        }
    }

    val typed = LoggedSet(
        id = "calculator",
        weight = weightText.toDoubleOrNull()?.let(unit::toLb),
        reps = repsText.toIntOrNull(),
        seconds = secondsText.toIntOrNull()
    )
    val typedLb = typed.weight
    if (bar > 0 && !timed && typedLb != null) {
        Text("(${withBarText(typedLb, bar, unit)})", style = MaterialTheme.typography.bodySmall)
    }
    val entered = typed.withBar(bar)
    val score = StrengthRanks.setScore(entered, standard, data.profile)
    if (score == null) {
        Text(if (timed) "Enter a time to see its rank." else "Enter a weight and reps to see its rank.")
    } else {
        val rank = StrengthRanks.rankFor(score)
        Text(
            "${rank.name} (${shown(score)})",
            style = MaterialTheme.typography.headlineSmall,
            color = rank.color,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        ScoreBar(score)
        if (!timed) {
            StrengthRanks.oneRepMaxLb(entered, standard.kind, data.profile.bodyweightLb!!)?.let { max ->
                Text(
                    "Estimated one-rep max: ${trimmed(unit.fromLb(max))} ${unit.symbol}" +
                        when {
                            standard.kind == LiftKind.BODYWEIGHT -> " including bodyweight"
                            bar > 0 -> " with bar"
                            else -> ""
                        },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
    HorizontalDivider()

    val reps = (repsText.toIntOrNull() ?: 1).coerceIn(1, StrengthRanks.MAX_REPS)
    Text(
        when {
            timed -> "Time needed for each rank"
            standard.kind == LiftKind.BODYWEIGHT -> "Added weight needed for each rank"
            bar > 0 -> "Weight needed for each rank (${unit.symbol}, with bar in parentheses)"
            else -> "Weight needed for each rank (${unit.symbol}${if (standard.perDumbbell) " per dumbbell" else ""})"
        },
        style = MaterialTheme.typography.titleMedium
    )
    if (!timed) {
        TableRow("Rank", "1 rep", if (reps > 1) "$reps reps" else "")
    }
    StrengthRanks.RANKS.drop(1).forEach { rank ->
        if (timed) {
            TableRow(rank.name, formatSeconds(StrengthRanks.secondsFor(rank, standard, sex)), "", rank)
        } else {
            fun needed(count: Int): String {
                val lb = StrengthRanks.weightFor(rank, standard, data.profile, count) ?: return "--"
                // Rounded up to the next half unit, so lifting what's shown really does earn it. With a
                // bar, that's the weight to log (never below an empty bar), then the total.
                val value = ceil(unit.fromLb(if (bar > 0) max(0.0, lb - bar) else lb) * 2 - 1e-6) / 2
                if (bar > 0) return "${trimmed(value)}\n(${trimmed(value + unit.fromLb(bar))})"
                return if (standard.kind == LiftKind.BODYWEIGHT && value > 0) "+${trimmed(value)}" else trimmed(value)
            }
            TableRow(rank.name, needed(1), if (reps > 1) needed(reps) else "", rank)
        }
    }
}

@Composable
private fun TableRow(first: String, second: String, third: String, rank: Rank? = null) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(first, color = rank?.color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.4f))
        Text(second, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(third, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

private fun describe(set: LoggedSet, standard: Standard?, unit: WeightUnit, barLb: Double): String = when {
    standard?.kind == LiftKind.TIME -> set.seconds?.let(::formatSeconds) ?: "?"
    standard?.kind == LiftKind.BODYWEIGHT && (set.weight ?: 0.0) == 0.0 -> "bodyweight x ${set.reps}"
    else -> formatSet(set, unit, barLb)
}

private fun trimmed(value: Double): String = String.format(Locale.US, "%.1f", value).removeSuffix(".0")

/** Digits with one decimal point (a comma counts), and a leading minus where it makes sense. */
private fun decimalText(text: String, allowNegative: Boolean): String {
    var seenDot = false
    return buildString {
        for (c in text) {
            if (c.isDigit()) append(c)
            else if ((c == '.' || c == ',') && !seenDot) {
                append('.')
                seenDot = true
            } else if (allowNegative && (c == '-' || c == '−' || c == '–') && isEmpty()) {
                append('-')
            }
        }
    }
}
