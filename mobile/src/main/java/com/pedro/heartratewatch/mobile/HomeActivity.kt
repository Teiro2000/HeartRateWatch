package com.pedro.heartratewatch.mobile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Back to the main menu from anywhere, clearing the screens stacked above it. */
fun goToMainMenu(context: Context) {
    context.startActivity(
        Intent(context, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )
}

/**
 * What the app opens to: the streak and strength rank, and the way to today's stretches
 * (StretchActivity) or the gym log (WorkoutActivity).
 */
class HomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PipBoyTheme { HomeScreen() }
        }
    }
}

/** What the system back button does for the current activity -- for screens that show their own Back button. */
@Composable
fun rememberSystemBack(): () -> Unit {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    return { dispatcher?.onBackPressed() }
}

/**
 * The "< Back" and "Main menu" buttons shown top-left on every screen below the main menu. [onBack]
 * null hides Back (for a screen that is itself a menu, where Back would be the same as Main menu).
 */
@Composable
fun NavButtons(onBack: (() -> Unit)?, onMainMenu: () -> Unit) {
    // Two separate bordered buttons with a clear gap, so Back can't be mistaken for Main menu.
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        if (onBack != null) OutlinedButton(onClick = onBack) { Text("< Back") }
        OutlinedButton(onClick = onMainMenu) { Text("Main Menu") }
    }
}

/** A number with its label under it. */
@Composable
internal fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One row in a menu list (the Workout menu): label on the left, chevron on the right. */
@Composable
fun MenuListRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(">", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val app = context.applicationContext
    val stretches by remember { StretchRepository(app).stateFlow }.collectAsStateWithLifecycle(initialValue = StretchState())
    val workouts by remember { WorkoutRepository(app).historyFlow }.collectAsStateWithLifecycle(initialValue = emptyList())
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    // The streak is the stretches: a day counts once its whole routine is ticked off.
    val streak = Stretches.streakDays(stretches.completedDays, today)
    val recordsRepository = remember { RecordsRepository(app) }
    val pendingRecords by recordsRepository.pendingFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val bannerScope = rememberCoroutineScope()

    val reminderRepository = remember { StretchReminderRepository(app) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { RetiredData.purge(app) }
        WorkoutRepository(app).ensurePlank()
        WorkoutRepository(app).applyDataFixes()
        // Re-arm the daily reminder alarm whenever the app opens (it's cleared if the app was force-stopped).
        val config = reminderRepository.current()
        StretchReminder.schedule(app, config)
        // The reminder is on from the start, so ask (once) to be allowed to show it.
        if (config.enabled && !StretchReminder.canNotify(app) && reminderRepository.takePermissionAsk()) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(today) { StretchRepository(app).ensureToday(today) }

    val last = workouts.maxOfOrNull { it.startedAtMillis }
        ?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "--"
    val done = stretches.doneOn(today)
    val total = stretches.routine.size
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Pulse Guard", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem("Stretch streak", if (streak > 0) "$streak d" else "--")
                StatItem("Today's stretches", if (today in stretches.completedDays) "Done" else "$done of $total")
                StatItem("Last workout", last)
            }
            if (pendingRecords.isNotEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (pendingRecords.size == 1) "New personal best" else "${pendingRecords.size} new personal bests",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        pendingRecords.takeLast(5).forEach { Text(it.text, style = MaterialTheme.typography.bodySmall) }
                        TextButton(onClick = { bannerScope.launch { recordsRepository.markSeen() } }) { Text("Nice") }
                    }
                }
            }
            OverallSummary(rememberRankData(context)) { context.startActivity(RankActivity.intent(context)) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                HomeTile("Stretch", Icons.Outlined.SelfImprovement, Modifier.weight(1f)) {
                    context.startActivity(Intent(context, StretchActivity::class.java))
                }
                HomeTile("Workout", Icons.Outlined.FitnessCenter, Modifier.weight(1f)) {
                    context.startActivity(Intent(context, WorkoutActivity::class.java))
                }
            }
            OutlinedButton(
                onClick = { context.startActivity(Intent(context, WeeklyRecapActivity::class.java)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Weekly Recap")
            }
            OutlinedButton(
                onClick = { context.startActivity(Intent(context, AppSettingsActivity::class.java)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Settings")
            }
        }
    }
}

@Composable
private fun HomeTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(modifier = modifier.aspectRatio(1f).clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text(label, style = MaterialTheme.typography.titleLarge)
        }
    }
}
