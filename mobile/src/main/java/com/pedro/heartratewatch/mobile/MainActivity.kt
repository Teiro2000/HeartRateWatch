package com.pedro.heartratewatch.mobile

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.core.content.ContextCompat
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val settingsRepository by lazy { SettingsRepository(applicationContext) }
    private val runHistoryRepository by lazy { RunHistoryRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PipBoyTheme {
                SettingsScreen(settingsRepository, runHistoryRepository)
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    repository: SettingsRepository,
    runHistoryRepository: RunHistoryRepository
) {
    val context = LocalContext.current
    // Units for the numbers shown on this menu (shared by every activity).
    val saved by repository.settingsFlow.collectAsStateWithLifecycle(initialValue = TrainingSettings())
    val runs by runHistoryRepository.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val liveRun by LiveRunState.state.collectAsStateWithLifecycle()
    // The unit picked in the main Settings for showing distances beats the target's unit.
    val displayOverride by remember { DisplayDistanceUnitRepository(context.applicationContext).overrideFlow }
        .collectAsStateWithLifecycle(initialValue = null)
    val selectedCardio by remember { SelectedCardioRepository(context.applicationContext).selectedFlow }
        .collectAsStateWithLifecycle(initialValue = ActivityType.RUN)
    var settingsExpanded by remember { mutableStateOf(false) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            // Same spacing as the Workout menu.
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                NavButtons(onBack = null, onMainMenu = { goToMainMenu(context) })
                Text(
                    "Pulse Guard",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }
            HorizontalDivider()

            if (liveRun.isActive) {
                LiveRunStatsRow(liveRun, displayOverride?.let { saved.copy(distanceUnit = it) } ?: saved)
            } else {
                DashboardStatsRow(
                    thisMonth = formatDistance(thisMonthDistanceMeters(runs).toFloat(), displayOverride ?: saved.distanceUnit),
                    lastWorkout = runs.maxByOrNull { it.startedAtMillis }
                        ?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it.startedAtMillis)) }
                        ?: "--"
                )
            }
            HorizontalDivider()

            TrackingControls(liveRun, selectedCardio)
            MenuListRowWithValue("Select Exercise", Icons.AutoMirrored.Outlined.DirectionsRun, selectedCardio.displayName()) {
                context.startActivity(Intent(context, SelectExerciseActivity::class.java))
            }
            MenuListRow("Leaderboard", Icons.Outlined.EmojiEvents) { context.startActivity(Intent(context, LeaderboardActivity::class.java)) }
            MenuListRow("Stats", Icons.AutoMirrored.Outlined.ShowChart) { context.startActivity(Intent(context, MonthlyChartActivity::class.java)) }
            MenuListRow("History", Icons.Outlined.History) { context.startActivity(Intent(context, RunHistoryActivity::class.java)) }

            HorizontalDivider()
            // The per-activity settings (pace, distance target and so on) start closed, down here.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { settingsExpanded = !settingsExpanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Settings ${if (settingsExpanded) "▲" else "▼"}", style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()
            if (settingsExpanded) CardioSettingsContent(repository)
        }
    }
}

/**
 * The Cardio settings (per-activity pace and target, plus break length and warmup), shown on the
 * Cardio menu. Edits save themselves shortly after you stop typing.
 */
@Composable
private fun CardioSettingsContent(repository: SettingsRepository) {
    // Pace / target settings are kept per activity; this picks which one the sections below edit.
    var selectedActivity by remember { mutableStateOf(ActivityType.RUN) }
    val saved by remember(selectedActivity) { repository.settingsFlow(selectedActivity) }
        .collectAsStateWithLifecycle(initialValue = defaultSettingsFor(selectedActivity))
    var draft by remember(saved) { mutableStateOf(saved) }
    val paceUnit = draft.paceUnit
    val targetDistanceUnit = draft.distanceUnit

    // Auto-saves shortly after the user stops editing, rather than requiring an explicit Save tap.
    // Debounced, not immediate: LaunchedEffect cancels and restarts its delay every time `draft`
    // changes, so typing several digits in a row collapses into a single save once they pause.
    // NumberField/PaceField only ever call onChange with a fully parsed value, so `draft` is
    // always internally valid here -- nothing blank ever gets this far.
    LaunchedEffect(draft) {
        if (draft == saved) return@LaunchedEffect
        delay(500)
        repository.save(selectedActivity, draft)
    }

    // Which single section is open is tracked here rather than by each AccordionSection, so
    // opening one closes whichever other one was open instead of them stacking up.
    var expandedInnerSection by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ActivityPickerRow(selectedActivity) { selectedActivity = it }

            AccordionSection(
                "General",
                expanded = expandedInnerSection == "General",
                onToggle = { expandedInnerSection = if (expandedInnerSection == "General") null else "General" }
            ) {
                NumberFieldWithInfo(
                    "Break length (seconds)",
                    draft.breakTimerSeconds,
                    info = "After a too fast alert, no new pace alerts play for this long.",
                    onChange = { draft = draft.copy(breakTimerSeconds = it) }
                )
                NumberFieldWithInfo(
                    "Warmup period (seconds)",
                    draft.warmupSeconds,
                    info = "For this long after you start, you won't get pace too slow alerts.",
                    onChange = { draft = draft.copy(warmupSeconds = it) }
                )
                // The target follows the activity picked above. It applies to every activity,
                // including the stationary bike (it just earns a star in History).
                DistanceUnitField(
                    "Distance target (optional, 0 = none)",
                    draft.distanceTargetMeters,
                    unit = targetDistanceUnit,
                    onUnitChange = { draft = draft.copy(distanceUnit = it) },
                    onMetersChange = { draft = draft.copy(distanceTargetMeters = it) }
                )
            }

            if (selectedActivity.usesGps) {
            AccordionSection(
                "Pace",
                expanded = expandedInnerSection == "Pace",
                onToggle = { expandedInnerSection = if (expandedInnerSection == "Pace") null else "Pace" }
            ) {
                SwitchRow(if (selectedActivity.showsSpeed) "Enable speed alerts" else "Enable pace alerts", draft.paceAlertsEnabled) {
                    draft = draft.copy(paceAlertsEnabled = it)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pace unit")
                    UnitDropdown(
                        selected = paceUnit,
                        options = PACE_UNITS,
                        onSelect = { draft = draft.copy(paceUnit = it) }
                    )
                }
                if (selectedActivity.showsSpeed) {
                    // A bike is measured in km/h or mph; the limits are still stored as pace internally.
                    SpeedField(
                        "Slowest allowed speed (${speedUnitLabel(paceUnit)})",
                        draft.slowestPaceSecPerKm,
                        paceUnit,
                        resetKey = selectedActivity,
                        onChange = { draft = draft.copy(slowestPaceSecPerKm = it) }
                    )
                    SpeedField(
                        "Fastest allowed speed (${speedUnitLabel(paceUnit)})",
                        draft.fastestPaceSecPerKm,
                        paceUnit,
                        resetKey = selectedActivity,
                        onChange = { draft = draft.copy(fastestPaceSecPerKm = it) }
                    )
                } else {
                    val fastestSecPerUnit = (draft.fastestPaceSecPerKm * (paceUnit.metersPerUnit / 1000.0)).roundToInt()
                    PaceField(
                        "Fastest allowed pace (per ${paceUnit.symbol})",
                        fastestSecPerUnit,
                        onChange = { enteredSecPerUnit ->
                            draft = draft.copy(
                                fastestPaceSecPerKm = (enteredSecPerUnit * (1000.0 / paceUnit.metersPerUnit)).roundToInt()
                            )
                        }
                    )
                    val slowestSecPerUnit = (draft.slowestPaceSecPerKm * (paceUnit.metersPerUnit / 1000.0)).roundToInt()
                    PaceField(
                        "Slowest allowed pace (per ${paceUnit.symbol})",
                        slowestSecPerUnit,
                        onChange = { enteredSecPerUnit ->
                            draft = draft.copy(
                                slowestPaceSecPerKm = (enteredSecPerUnit * (1000.0 / paceUnit.metersPerUnit)).roundToInt()
                            )
                        }
                    )
                }
            }

            }
    }
}

/**
 * Collapsible group of settings. `expanded`/`onToggle` are owned by the caller rather than kept
 * internally, so the caller can enforce that only one of its sections (General/Pace) is ever open
 * at once -- opening one closes whichever other one was open, instead of them stacking up
 * independently.
 */
@Composable
internal fun AccordionSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(if (expanded) "▲" else "▼")
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
        HorizontalDivider()
    }
}

/** The loudness of all alerts: one slider from quieter (-20 dB) to boosted (+12 dB), and a button to hear it. */
@Composable
internal fun AlertVolumeControl(initialDb: Int, onTest: () -> Unit, onVolumeChange: (Int) -> Unit) {
    var db by remember { mutableStateOf(initialDb) }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Volume: ${if (db > 0) "+" else ""}$db dB" + if (db == 0) " (default)" else "",
                style = MaterialTheme.typography.titleSmall
            )
            OutlinedButton(onClick = onTest) { Text("Test") }
        }
        Slider(
            value = db.toFloat(),
            onValueChange = {
                db = it.roundToInt()
                onVolumeChange(db)
            },
            valueRange = AlertPlayer.MIN_VOLUME_DB.toFloat()..AlertPlayer.MAX_VOLUME_DB.toFloat(),
            steps = AlertPlayer.MAX_VOLUME_DB - AlertPlayer.MIN_VOLUME_DB - 1
        )
    }
}

/**
 * "Start Cardio" begins tracking the selected activity with the phone's GPS; while a session is
 * running it turns into a Stop button.
 */
@Composable
private fun TrackingControls(liveRun: LiveRunState.Snapshot, selected: ActivityType) {
    val context = LocalContext.current
    var pendingType by remember { mutableStateOf<ActivityType?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val type = pendingType
        pendingType = null
        // Location is required; the notification permission (Android 13+) only affects whether the
        // ongoing "tracking" notice is shown.
        if (type != null && results[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            PhoneTrackingService.start(context, type)
        }
    }

    fun begin(type: ActivityType) {
        val needed = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val locationGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (locationGranted) {
            PhoneTrackingService.start(context, type)
        } else {
            pendingType = type
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    if (liveRun.isActive) {
        OutlinedButton(
            onClick = { PhoneTrackingService.stop(context) },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Stop Cardio", color = MaterialTheme.colorScheme.error) }
    } else {
        // Same filled green button as "Start Workout" on the Workout menu; it starts whatever is selected.
        Button(onClick = { begin(selected) }, modifier = Modifier.fillMaxWidth()) {
            Text("Start Cardio")
        }
    }
}

/** Picks which activity the settings sections below edit. */
@Composable
private fun ActivityPickerRow(selected: ActivityType, onSelect: (ActivityType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Settings below are saved separately for each activity:", style = MaterialTheme.typography.bodySmall)
        Box {
            // Outlined, with the same arrow the sections use: down while closed, up while the list is open.
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selected.displayName())
                    Text(if (open) "▲" else "▼")
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                ACTIVITY_ORDER.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type.displayName()) },
                        onClick = { onSelect(type); open = false }
                    )
                }
            }
        }
    }
}

/**
 * A speed limit entered in km/h or mph, converted to/from the pace (seconds per km) stored for it.
 * Holds its own text so a value like "25.5" isn't rewritten to the rounded-trip "25.53" while typing.
 */
@Composable
private fun SpeedField(label: String, secPerKm: Int, unit: DistanceUnit, resetKey: Any, onChange: (Int) -> Unit) {
    fun shown(sec: Int) = formatDecimal(speedInUnit(speedKmhFromPace(sec), unit).toFloat())
    var text by remember(resetKey, unit) { mutableStateOf(shown(secPerKm)) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            var seenDot = false
            val filtered = buildString {
                for (c in typed) {
                    if (c.isDigit()) append(c) else if (c == '.' && !seenDot) { append(c); seenDot = true }
                }
            }
            text = filtered
            val speed = filtered.toDoubleOrNull()
            if (speed != null && speed > 0.0) onChange(paceFromSpeedKmh(speedKmhFromUnit(speed, unit)))
        },
        label = { Text(label) },
        isError = text.toDoubleOrNull()?.let { it <= 0.0 } ?: true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Tap-to-reveal unit picker, matching the "value box + unit box" pattern of the mock. */
@Composable
internal fun UnitDropdown(selected: DistanceUnit, options: List<DistanceUnit>, onSelect: (DistanceUnit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(selected.symbol)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { unit ->
                DropdownMenuItem(
                    text = { Text(unit.symbol) },
                    onClick = {
                        onSelect(unit)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * A distance field entered in whatever [unit] is currently selected, converted to/from the
 * canonical `meters` value the rest of the app (alerts, RunSummary) actually uses -- changing the
 * display unit never changes what's stored.
 */
@Composable
private fun DistanceUnitField(
    label: String,
    meters: Float?,
    unit: DistanceUnit,
    onUnitChange: (DistanceUnit) -> Unit,
    onMetersChange: (Float?) -> Unit
) {
    val displayValue = meters?.let { (it / unit.metersPerUnit).toFloat() } ?: 0f
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DecimalField(
            label,
            displayValue,
            optional = true,
            onChange = { entered -> onMetersChange(if (entered > 0f) (entered * unit.metersPerUnit).toFloat() else null) },
            modifier = Modifier.weight(1f)
        )
        UnitDropdown(selected = unit, options = DistanceUnit.entries, onSelect = onUnitChange)
    }
}

/** Pace entry as "m:ss" text (e.g. "5:30"), rather than raw seconds, for the unit already shown in [label]. */
/** Pace entered as separate Min/Sec number boxes -- no colon to type, just digits in each,
 * reusing NumberField (and its digit-only filtering) for both. */
@Composable
private fun PaceField(
    label: String,
    secPerUnit: Int,
    onChange: (Int) -> Unit
) {
    val minutes = secPerUnit / 60
    val seconds = secPerUnit % 60

    Column {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NumberField(
                "Min",
                minutes,
                onChange = { newMinutes -> onChange(newMinutes * 60 + seconds) },
                modifier = Modifier.weight(1f)
            )
            NumberField(
                "Sec",
                seconds,
                onChange = { newSeconds -> onChange(minutes * 60 + newSeconds) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** A NumberField with an (i) button beside it that explains the setting in a popup, so the label
 * itself can stay short. */
@Composable
private fun NumberFieldWithInfo(
    label: String,
    value: Int,
    info: String,
    onChange: (Int) -> Unit
) {
    var showInfo by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NumberField(label, value, onChange = onChange, modifier = Modifier.weight(1f))
        IconButton(onClick = { showInfo = true }) {
            // A drawn circled "i" rather than a vector icon: the icons library isn't a dependency
            // here and one glyph doesn't justify adding it.
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .semantics { contentDescription = "About $label" },
                contentAlignment = Alignment.Center
            ) {
                Text("i", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(label) },
            text = { Text(info) },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } }
        )
    }
}

@Composable
private fun NumberField(
    label: String,
    value: Int,
    optional: Boolean = false,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    // Local text state (rather than deriving straight from `value`) so the field can sit empty
    // mid-edit instead of snapping back to the last valid number -- onChange only fires once the
    // text parses to a real Int again. Keyed on `value` so an edit in a sibling field (which
    // recomposes this one with the same value) doesn't clobber text the user is still typing.
    var text by remember(value) { mutableStateOf(value.toString()) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = text,
        onValueChange = { newText ->
            // Actively strips anything non-digit (not just hinting a numeric keyboard) so pasted
            // or externally-typed text can't leave garbage in the field that silently fails to
            // parse -- the keyboard type alone doesn't stop that.
            val filtered = newText.filter { it.isDigit() }
            text = filtered
            val parsed = filtered.toIntOrNull()
            when {
                parsed != null -> onChange(parsed)
                filtered.isBlank() && optional -> onChange(0)
            }
        },
        label = { Text(label) },
        isError = text.isBlank() && !optional,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }),
        modifier = modifier
    )
}

/**
 * Like NumberField, but allows one decimal point -- used only for the distance target, where
 * whole km/mi is often too coarse (e.g. "5.5 km"). Everywhere else on this screen stays
 * whole-number-only on purpose (seconds and min/sec don't have a meaningful fractional input), so
 * this is its own field rather than a flag on NumberField.
 */
@Composable
private fun DecimalField(
    label: String,
    value: Float,
    optional: Boolean = false,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    var text by remember(value) { mutableStateOf(formatDecimal(value)) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = text,
        onValueChange = { newText ->
            // Digits and at most one decimal point -- a second "." typed by mistake is dropped
            // rather than left in to silently fail to parse, same spirit as NumberField's filter.
            var seenDot = false
            val filtered = buildString {
                for (c in newText) {
                    if (c.isDigit()) append(c)
                    else if (c == '.' && !seenDot) {
                        append(c)
                        seenDot = true
                    }
                }
            }
            text = filtered
            val parsed = filtered.toFloatOrNull()
            when {
                parsed != null -> onChange(parsed)
                filtered.isBlank() && optional -> onChange(0f)
            }
        },
        label = { Text(label) },
        isError = text.isBlank() && !optional,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }),
        modifier = modifier
    )
}

/** "5" for a whole number, "5.5" for a fraction -- never "5.00"/"5.50" (trailing zeros look like
 * the field expects two decimal places of precision, which it doesn't). Rounded to 2 decimal
 * places since dividing meters by a unit like miles rarely lands on a clean value. */
private fun formatDecimal(value: Float): String =
    String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** At-a-glance home screen stats, derived straight from run history -- no separate stored state,
 * so they can never drift from what Run History/the leaderboard/the monthly chart themselves show. */
@Composable
private fun DashboardStatsRow(thisMonth: String, lastWorkout: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        StatItem("This month", thisMonth)
        StatItem("Last cardio session", lastWorkout)
    }
}

/** Takes over the same slot as DashboardStatsRow while a session is active (see LiveRunState). */
@Composable
private fun LiveRunStatsRow(state: LiveRunState.Snapshot, settings: TrainingSettings) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        if (state.activityType.usesGps) {
            if (state.activityType.showsSpeed) {
                StatItem("Speed", state.currentPaceSecPerKm?.let { formatSpeed(it, settings.paceUnit) } ?: "--")
            } else {
                StatItem("Pace", state.currentPaceSecPerKm?.let { formatPace(it, settings.paceUnit) } ?: "--")
            }
            StatItem("Distance", formatDistance(state.distanceMeters, settings.distanceUnit))
        } else {
            StatItem("Activity", state.activityType.displayName())
        }
    }
}

@Composable
internal fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
