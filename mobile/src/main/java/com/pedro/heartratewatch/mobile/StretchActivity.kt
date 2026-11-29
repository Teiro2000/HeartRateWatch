package com.pedro.heartratewatch.mobile

import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Today's stretches: breathing and the work for your curve, then a few random moves, with a timer for
 * each and a tick that keeps the streak.
 */
class StretchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PipBoyTheme { StretchScreen() } }
    }
}

/** What the running timer is on: which move, which part of it, and the seconds left of that part. */
private data class TimerState(val id: String, val phase: TimerPhase, val secondsLeft: Int)

@Composable
private fun StretchScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { StretchRepository(context.applicationContext) }
    val state by repository.stateFlow.collectAsStateWithLifecycle(initialValue = StretchState())
    val back = rememberSystemBack()

    // Re-read on every return, so a screen left open overnight moves on to the new day.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    LaunchedEffect(today) { repository.ensureToday(today) }

    // The move being timed (null when none); only one runs at a time.
    var running by remember { mutableStateOf<Stretch?>(null) }
    var timer by remember { mutableStateOf<TimerState?>(null) }
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }
    val view = LocalView.current
    DisposableEffect(running != null) {
        view.keepScreenOn = running != null
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(running) {
        val stretch = running ?: return@LaunchedEffect
        val phases = CurveWork.phases(stretch)
        for ((index, phase) in phases.withIndex()) {
            if (index > 0) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 250)
            // Counted against the clock, so the seconds don't drift.
            val end = SystemClock.elapsedRealtime() + phase.seconds * 1000L
            while (true) {
                val left = end - SystemClock.elapsedRealtime()
                if (left <= 0) break
                timer = TimerState(stretch.id, phase, ((left + 999) / 1000).toInt())
                delay(minOf(left, 200L))
            }
        }
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
        repository.setDone(today, stretch.id, true)
        timer = null
        // Let the last beep sound before anything else restarts this effect.
        delay(600)
        running = null
    }

    val routine = if (state.day == today) state.routine else emptyList()
    val doneCount = state.doneOn(today)
    val streak = Stretches.streakDays(state.completedDays, today)

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                NavButtons(onBack = back, onMainMenu = { goToMainMenu(context) })
                Text(
                    "Today's Stretches",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }
            if (routine.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatItem("Done", "$doneCount of ${routine.size}")
                    StatItem("Streak", if (streak > 0) "$streak d" else "--")
                    StatItem("About", "${Stretches.minutes(routine)} min")
                }
                if (today in state.completedDays) {
                    Text(
                        "Done for today. Nice work.",
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    running = null
                    timer = null
                    context.startActivity(Intent(context, CurveActivity::class.java))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("My curve and exercises") }
            if (routine.isNotEmpty() && !state.curve.isSet) {
                Text(
                    "Enter your curve to get breathing and strengthening for your own sides.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            routine.forEach { stretch ->
                val done = stretch.id in state.done
                val current = timer?.takeIf { it.id == stretch.id }
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    border = if (current != null) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stretch.name, style = MaterialTheme.typography.titleMedium)
                                val amount = if (stretch.breaths > 0) "${stretch.breaths} breaths" else "${stretch.seconds} s"
                                Text(
                                    "${stretch.area.label}  |  $amount" + if (stretch.perSide) " each side" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Checkbox(
                                checked = done,
                                onCheckedChange = { ticked -> scope.launch { repository.setDone(today, stretch.id, ticked) } }
                            )
                        }
                        if (stretch.how.isNotBlank()) Text(stretch.how, style = MaterialTheme.typography.bodySmall)
                        // The drawing shows where each breath goes, and lights up the side in turn while timing.
                        if (stretch.id == CurveWork.BREATHING_ID && (state.curve.isSet || current != null)) {
                            CurveDiagram(state.curve, highlight = current?.phase?.breath, height = 220.dp)
                        }
                        if (current != null) {
                            Text(
                                "${current.phase.title}: ${formatSeconds(current.secondsLeft)}",
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            listOf(current.phase.cue, current.phase.count).filter { it.isNotBlank() }.forEach {
                                Text(it, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            }
                            OutlinedButton(onClick = { running = null; timer = null }, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
                        } else {
                            Button(
                                onClick = { timer = null; running = stretch },
                                enabled = running == null,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Start timer") }
                        }
                    }
                }
            }
            if (routine.isNotEmpty()) {
                OutlinedButton(
                    onClick = { running = null; timer = null; scope.launch { repository.shuffle(today) } },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Different stretches") }
            }
            Text(
                "These aren't a treatment plan for scoliosis, and the app can't check your form: a physiotherapist can " +
                    "tailor exercises to your curve. The curve work follows only the sides you entered. Move gently, and stop " +
                    "if anything hurts or you feel dizzy.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}
