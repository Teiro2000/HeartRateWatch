package com.pedro.heartratewatch.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** App-wide settings, opened from the main menu. */
class AppSettingsActivity : ComponentActivity() {

    private val themePreferenceRepository by lazy { ThemePreferenceRepository(applicationContext) }
    private val workoutRepository by lazy { WorkoutRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PipBoyTheme { AppSettingsScreen(themePreferenceRepository, workoutRepository) }
        }
    }
}

@Composable
private fun AppSettingsScreen(
    themePreferenceRepository: ThemePreferenceRepository,
    workoutRepository: WorkoutRepository
) {
    val scope = rememberCoroutineScope()
    val useLightTheme by themePreferenceRepository.useLightThemeFlow.collectAsStateWithLifecycle(initialValue = false)
    val back = rememberSystemBack()
    val context = LocalContext.current
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = back) { Text("< Back") }
            Text(
                "Settings",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Light mode", modifier = Modifier.weight(1f))
                Switch(
                    checked = useLightTheme,
                    onCheckedChange = { scope.launch { themePreferenceRepository.setUseLightTheme(it) } }
                )
            }
            HorizontalDivider()
            // Workout: the unit weights are shown and entered in.
            val weightUnit by workoutRepository.weightUnitFlow.collectAsStateWithLifecycle(initialValue = WeightUnit.LB)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Weight unit")
                    Text("For weights and bodyweight.", style = MaterialTheme.typography.bodySmall)
                }
                WeightUnit.entries.forEach { option ->
                    if (option == weightUnit) {
                        Button(onClick = {}) { Text(option.symbol) }
                    } else {
                        OutlinedButton(onClick = { scope.launch { workoutRepository.setWeightUnit(option) } }) { Text(option.symbol) }
                    }
                }
            }
            HorizontalDivider()
            // Backup: everything on this phone in one file, and back again.
            var backupMessage by remember { mutableStateOf<String?>(null) }
            var confirmRestore by remember { mutableStateOf(false) }
            val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                if (uri != null) scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.openOutputStream(uri)!!.use { Backup.write(context.applicationContext, it) } }
                    }
                    backupMessage = result.fold({ "Backup saved." }, { "Couldn't write the backup: ${it.message ?: "unknown error"}" })
                }
            }
            val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) scope.launch {
                    val restored = withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.openInputStream(uri)!!.use { Backup.restore(context.applicationContext, it) } }
                            .getOrDefault(false)
                    }
                    // On success the app restarts itself, so only a bad file gets here.
                    if (!restored) backupMessage = "That isn't a PulseGuard backup, so nothing was changed."
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Backup")
                    Text(
                        "All your workouts and settings in one file.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                // As wide as the widest button, so the text beside it keeps the rest of the row.
                Column(modifier = Modifier.width(IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        saveBackup.launch("PulseGuard backup ${java.time.LocalDate.now()}.zip")
                    }, modifier = Modifier.fillMaxWidth()) { Text("Back up") }
                    OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth()) { Text("Restore") }
                }
            }
            HorizontalDivider()
            if (confirmRestore) {
                AlertDialog(
                    onDismissRequest = { confirmRestore = false },
                    title = { Text("Restore from a backup?") },
                    text = {
                        Text(
                            "Everything on this phone (workouts, bodyweight, settings) is replaced by what's in the backup, " +
                                "and the app restarts. Back up first if you want to keep what's here."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmRestore = false
                            pickBackup.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }) { Text("Choose backup") }
                    },
                    dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
                )
            }
            backupMessage?.let { message ->
                AlertDialog(
                    onDismissRequest = { backupMessage = null },
                    text = { Text(message) },
                    confirmButton = { TextButton(onClick = { backupMessage = null }) { Text("OK") } }
                )
            }
        }
    }
}
