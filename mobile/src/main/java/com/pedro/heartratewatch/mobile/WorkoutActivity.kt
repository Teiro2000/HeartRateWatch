package com.pedro.heartratewatch.mobile

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pedro.heartratewatch.mobile.theme.PipBoyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * The gym log: an exercise database, reusable templates (e.g. "Leg day"), a notepad-style screen
 * for logging sets/intensity/notes during a workout, and a history of past ones. Phone-only.
 */
class WorkoutActivity : ComponentActivity() {

    private val repository by lazy { WorkoutRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PipBoyTheme { WorkoutApp(repository) }
        }
    }
}

private sealed interface Screen {
    data object Menu : Screen
    data object ChooseTemplate : Screen
    data object Active : Screen
    data object Templates : Screen
    data class TemplateEdit(val id: String?) : Screen
    data object Exercises : Screen
    data object History : Screen
    data object Progress : Screen
    data class HistoryDetail(val id: String) : Screen
}

private fun parentOf(screen: Screen): Screen = when (screen) {
    is Screen.TemplateEdit -> Screen.Templates
    is Screen.HistoryDetail -> Screen.History
    else -> Screen.Menu
}

private val IntensityRed = Color(0xFFE53935)
private val IntensityYellow = Color(0xFFFBC02D)
private val IntensityGreen = Color(0xFF43A047)

private fun Intensity.color(): Color = when (this) {
    Intensity.HARD -> IntensityRed
    Intensity.OK -> IntensityYellow
    Intensity.EASY -> IntensityGreen
}

@Composable
private fun WorkoutApp(repository: WorkoutRepository) {
    val scope = rememberCoroutineScope()
    val exercises by repository.exercisesFlow.collectAsStateWithLifecycle(initialValue = DEFAULT_EXERCISES)
    val templates by repository.templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by repository.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val unit by repository.weightUnitFlow.collectAsStateWithLifecycle(initialValue = WeightUnit.LB)
    val context = LocalContext.current

    // The in-progress workout is edited in memory (so typing is instant) and saved to storage a
    // moment after each change, so closing the app mid-workout never loses it.
    var active by remember { mutableStateOf<WorkoutLog?>(null) }
    var activeLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        active = repository.activeFlow.first()
        activeLoaded = true
    }
    LaunchedEffect(active, activeLoaded) {
        if (!activeLoaded) return@LaunchedEffect
        delay(400)
        repository.saveActive(active)
    }

    // Personal bests the workout just finished set; shown once in a dialog.
    var newBests by remember { mutableStateOf<List<String>>(emptyList()) }
    if (newBests.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { newBests = emptyList() },
            title = { Text("New personal best!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    newBests.forEach { Text(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    newBests = emptyList()
                    // Seen here, so the main menu banner doesn't show them again.
                    scope.launch { RecordsRepository(context.applicationContext).markSeen() }
                }) { Text("Nice") }
            }
        )
    }

    var screen by remember { mutableStateOf<Screen>(Screen.Menu) }
    BackHandler(enabled = screen != Screen.Menu) { screen = parentOf(screen) }

    // Importing a workout log from an Excel sheet (see WorkoutImporter): pick the file, preview what
    // it contains, and only import once confirmed.
    var importPlan by remember { mutableStateOf<WorkoutImporter.Plan?>(null) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)!!.use { WorkoutImporter.plan(it, exercises) }
                    }
                }
                result
                    .onSuccess { importPlan = it }
                    .onFailure { importMessage = "Couldn't read that file: ${it.message ?: "it isn't an Excel (.xlsx) or .csv file"}" }
            }
        }
    }
    // Export: writes every finished workout to a .csv file the user picks a place for.
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val count = history.size
                val result = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openOutputStream(uri)!!.use { WorkoutExporter.write(history, it) } }
                }
                importMessage = result.fold(
                    onSuccess = { "Exported $count workouts." },
                    onFailure = { "Couldn't write the file: ${it.message ?: "unknown error"}" }
                )
            }
        }
    }
    var showImportHelp by remember { mutableStateOf(false) }
    if (showImportHelp) {
        AlertDialog(
            onDismissRequest = { showImportHelp = false },
            title = { Text("Import workouts") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Use a .csv or Excel (.xlsx) file with one row per set and a header row on top:")
                    Text(
                        "Workout | Date | Exercise | Set | Weight (lb) | Reps | Exercise note | Intensity | Workout note",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Required: Workout and Exercise. Everything else is optional, and columns can be in any order.")
                    Text("• Workout: the workout's number. Rows with the same number are one workout.", style = MaterialTheme.typography.bodySmall)
                    Text("• Date: like 2025-03-14 or 2025-03-14 17:30 (or a real Excel date). If left out, workouts are spread one per day, ending today.", style = MaterialTheme.typography.bodySmall)
                    Text("• Exercise: the name. New names are added to your exercises.", style = MaterialTheme.typography.bodySmall)
                    Text("• Set, Reps: numbers. Rows for the same exercise are grouped into one exercise.", style = MaterialTheme.typography.bodySmall)
                    Text("• Weight: use the header \"Weight (kg)\" if the numbers are kg, otherwise they're lb. Use a negative weight for assisted exercises.", style = MaterialTheme.typography.bodySmall)
                    Text("• Intensity: Easy, OK or Hard.", style = MaterialTheme.typography.bodySmall)
                    Text("• Exercise note / Workout note: free text, on any row of that exercise or workout.", style = MaterialTheme.typography.bodySmall)
                    Text("Tip: Export writes a .csv file in this same format (plus a Workout ID column), so you can edit it and import it back. Re-importing the same workouts replaces them instead of duplicating.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportHelp = false; importPicker.launch(arrayOf("*/*")) }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { showImportHelp = false }) { Text("Cancel") } }
        )
    }
    importPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { importPlan = null },
            title = { Text("Import workouts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${plan.workouts.size} workouts, ${plan.setCount} sets, ${plan.newExercises.size} new exercises.")
                    Text("Workouts imported earlier from the same numbers are replaced, not duplicated.", style = MaterialTheme.typography.bodySmall)
                    plan.warnings.take(5).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (plan.warnings.size > 5) Text("...and ${plan.warnings.size - 5} more notes.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = plan.workouts.isNotEmpty(),
                    onClick = {
                        importPlan = null
                        scope.launch {
                            repository.importWorkouts(plan.workouts, plan.newExercises)
                            importMessage = "Imported ${plan.workouts.size} workouts."
                        }
                    }
                ) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { importPlan = null }) { Text("Cancel") } }
        )
    }
    importMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { importMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { importMessage = null }) { Text("OK") } }
        )
    }

    CompositionLocalProvider(
        LocalGoBack provides (if (screen == Screen.Menu) null else ({ screen = parentOf(screen) })),
        LocalGoToMainMenu provides {
            // Saved explicitly first: the debounced autosave above could otherwise miss the last
            // edit made in the half second before leaving.
            scope.launch {
                repository.saveActive(active)
                goToMainMenu(context)
            }
        }
    ) {
    Scaffold { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)) {
            when (val current = screen) {
                Screen.Menu -> MenuScreen(
                    active = active,
                    onResume = { screen = Screen.Active },
                    onDiscard = { active = null },
                    onStart = { screen = Screen.ChooseTemplate },
                    onTemplates = { screen = Screen.Templates },
                    onExercises = { screen = Screen.Exercises },
                    onHistory = { screen = Screen.History },
                    onProgress = { screen = Screen.Progress },
                    thisMonthVolume = formatVolume(unit.fromLb(monthlyVolumeLb(history)), unit),
                    lastWorkout = history.maxOfOrNull { it.startedAtMillis }
                        ?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) } ?: "--"
                )

                Screen.ChooseTemplate -> ChooseTemplateScreen(
                    templates = templates,
                    recent = recentTemplates(history, templates),
                    onPick = { template ->
                        val chosen = template?.exerciseIds.orEmpty().mapNotNull { id -> exercises.firstOrNull { it.id == id } }
                        active = WorkoutLog(
                            id = WorkoutRepository.newId(),
                            startedAtMillis = System.currentTimeMillis(),
                            templateName = template?.name ?: "Workout",
                            exercises = chosen.map { ExerciseLog(WorkoutRepository.newId(), it.id, it.name, timed = it.timed) },
                            templateId = template?.id
                        )
                        screen = Screen.Active
                    }
                )

                Screen.Active -> {
                    val workout = active
                    if (workout == null) {
                        screen = Screen.Menu
                    } else {
                        ActiveWorkoutScreen(
                            workout = workout,
                            history = history,
                            exercises = exercises,
                            unit = unit,
                            onChange = { active = it },
                            onCreateExercise = { name, timed -> repository.addExercise(name, timed) },
                            onFinish = {
                                scope.launch {
                                    repository.finish(workout)
                                    // The new workout isn't in `history` yet; check it against everything before it.
                                    val bests = workoutRecords(history + workout, workout, unit)
                                    if (bests.isNotEmpty()) {
                                        RecordsRepository(context.applicationContext)
                                            .add(bests.map { RecordEvent(System.currentTimeMillis(), it) })
                                        newBests = bests
                                    }
                                    active = null
                                    screen = Screen.Menu
                                }
                            },
                            onDiscard = {
                                active = null
                                screen = Screen.Menu
                            }
                        )
                    }
                }

                Screen.Templates -> TemplatesScreen(
                    templates = templates,
                    onNew = { screen = Screen.TemplateEdit(null) },
                    onEdit = { screen = Screen.TemplateEdit(it.id) },
                    onReorder = { ids -> scope.launch { repository.reorderTemplates(ids) } }
                )

                is Screen.TemplateEdit -> TemplateEditScreen(
                    existing = templates.firstOrNull { it.id == current.id },
                    exercises = exercises,
                    onCreateExercise = { name, timed -> repository.addExercise(name, timed) },
                    onSave = { template ->
                        scope.launch {
                            repository.saveTemplate(template)
                            screen = Screen.Templates
                        }
                    },
                    onDelete = { template ->
                        scope.launch {
                            repository.deleteTemplate(template.id)
                            screen = Screen.Templates
                        }
                    }
                )

                Screen.Exercises -> ExercisesScreen(
                    exercises = exercises,
                    onAdd = { name, timed -> scope.launch { repository.addExercise(name, timed) } },
                    onDelete = { scope.launch { repository.deleteExercise(it.id) } },
                    unused = unusedExercises(exercises, history, templates, active),
                    onDeleteUnused = { ids -> scope.launch { repository.deleteExercises(ids) } },
                    onRestoreDefaults = { scope.launch { repository.restoreDefaultExercises() } }
                )

                Screen.Progress -> ProgressScreen(history = history, unit = unit)

                Screen.History -> HistoryScreen(
                    history = history,
                    numbers = WorkoutExporter.numbering(history),
                    onOpen = { screen = Screen.HistoryDetail(it.id) },
                    onImport = { showImportHelp = true },
                    onExport = {
                        if (history.isEmpty()) importMessage = "There are no finished workouts to export yet."
                        else exportPicker.launch("PulseGuard workouts.csv")
                    },
                    onDeleteAll = { scope.launch { repository.deleteAllWorkouts() } }
                )

                is Screen.HistoryDetail -> {
                    val workout = history.firstOrNull { it.id == current.id }
                    if (workout == null) {
                        screen = Screen.History
                    } else {
                        HistoryDetailScreen(
                            workout = workout,
                            number = WorkoutExporter.numbering(history).getValue(workout.id),
                            unit = unit,
                            onDelete = {
                                scope.launch {
                                    repository.deleteWorkout(workout.id)
                                    screen = Screen.History
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    }
}

// ---------------------------------------------------------------- menu

/** Goes back to the main menu (saving the in-progress workout first) -- set by WorkoutApp. */
private val LocalGoToMainMenu = compositionLocalOf<() -> Unit> { {} }

/** One screen up (what the system back button does); null on the workout menu itself. */
private val LocalGoBack = compositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun ScreenTitle(text: String) {
    // "< Back" and "Main menu" buttons top-left; the title sits centered below them.
    Column(modifier = Modifier.fillMaxWidth()) {
        NavButtons(onBack = LocalGoBack.current, onMainMenu = LocalGoToMainMenu.current)
        Text(
            text,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        )
    }
}

@Composable
private fun MenuScreen(
    active: WorkoutLog?,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
    onStart: () -> Unit,
    onTemplates: () -> Unit,
    onExercises: () -> Unit,
    onHistory: () -> Unit,
    onProgress: () -> Unit,
    thisMonthVolume: String,
    lastWorkout: String
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmStartNew by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Pulse Guard")
        HorizontalDivider()
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatItem("Lifted this month", thisMonthVolume)
            StatItem("Last workout", lastWorkout)
        }
        HorizontalDivider()
        if (active != null) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("In progress: ${active.templateName}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Started ${formatDateTime(active.startedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onResume) { Text("Resume") }
                        OutlinedButton(onClick = { confirmDiscard = true }) { Text("Discard") }
                    }
                }
            }
        }
        // Starting another while one is in progress replaces it, so ask first.
        Button(onClick = { if (active != null) confirmStartNew = true else onStart() }, modifier = Modifier.fillMaxWidth()) { Text("Start Workout") }
        MenuListRow("Templates", Icons.Outlined.ViewAgenda, onTemplates)
        MenuListRow("Exercises", Icons.AutoMirrored.Outlined.FormatListBulleted, onExercises)
        MenuListRow("Stats", Icons.AutoMirrored.Outlined.ShowChart, onProgress)
        MenuListRow("History", Icons.Outlined.History, onHistory)
        HorizontalDivider()
    }
    if (confirmStartNew) {
        ConfirmDialog(
            text = "You already have a workout in progress (${active?.templateName}). Starting a new one will discard it, and nothing from it will be saved.",
            confirmLabel = "Start new",
            onConfirm = { confirmStartNew = false; onStart() },
            onDismiss = { confirmStartNew = false }
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            text = "Discard the workout in progress? Nothing from it will be saved.",
            confirmLabel = "Discard",
            onConfirm = { confirmDiscard = false; onDiscard() },
            onDismiss = { confirmDiscard = false }
        )
    }
}

@Composable
private fun ChooseTemplateScreen(
    templates: List<WorkoutTemplate>,
    recent: List<Pair<WorkoutTemplate, Long>>,
    onPick: (WorkoutTemplate?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle("Start Workout")
        Text("Pick a template, or start empty and add exercises as you go.", style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (recent.isNotEmpty()) {
                item(key = "recent-header") { Text("Recently used", style = MaterialTheme.typography.titleSmall) }
                items(recent, key = { "recent-${it.first.id}" }) { (template, lastUsed) ->
                    Button(onClick = { onPick(template) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${template.name}  (${formatDate(lastUsed)})")
                    }
                }
                item(key = "all-header") { Text("All templates", style = MaterialTheme.typography.titleSmall) }
            }
            items(templates, key = { it.id }) { template ->
                OutlinedButton(onClick = { onPick(template) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${template.name} (${template.exerciseIds.size})")
                }
            }
            item {
                OutlinedButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Empty workout")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- active workout

@Composable
private fun ActiveWorkoutScreen(
    workout: WorkoutLog,
    history: List<WorkoutLog>,
    exercises: List<Exercise>,
    unit: WeightUnit,
    onChange: (WorkoutLog) -> Unit,
    onCreateExercise: suspend (String, Boolean) -> Exercise,
    onFinish: () -> Unit,
    onDiscard: () -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    // Only one exercise is open at a time (an accordion); they all start closed.
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    // After a failed Finish, exercises with no data stay highlighted until they have some.
    var highlightEmpty by remember { mutableStateOf(false) }
    var emptyNames by remember { mutableStateOf<List<String>?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun update(id: String, transform: (ExerciseLog) -> ExerciseLog) {
        onChange(workout.copy(exercises = workout.exercises.map { if (it.id == id) transform(it) else it }))
    }

    val lastTemplateNote = remember(history, workout.templateId) { lastNoteForTemplate(history, workout.templateId) }
    val itemsBeforeExercises = 1 + if (lastTemplateNote != null) 1 else 0

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                ScreenTitle(workout.templateName)
                Text("Started ${formatDateTime(workout.startedAtMillis)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        // The notes left on the previous workout from the same template, so they're in front of you at the start.
        lastTemplateNote?.let { (previous, note) ->
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Notes from last time (${formatDate(previous.startedAtMillis)})", style = MaterialTheme.typography.titleSmall)
                        Text(note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        items(workout.exercises, key = { it.id }) { log ->
            ExerciseCard(
                log = log,
                unit = unit,
                expanded = openId == log.id,
                missingData = highlightEmpty && !log.hasData,
                lastTime = lastTimeFor(history, log.exerciseId),
                onToggleOpen = { openId = if (openId == log.id) null else log.id },
                onChange = { changed -> update(log.id) { changed } },
                onRemove = { onChange(workout.copy(exercises = workout.exercises.filterNot { it.id == log.id })) }
            )
        }
        item {
            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("+ Add exercise")
            }
        }
        item {
            NoteField(workout.note, "Workout notes") { onChange(workout.copy(note = it)) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 24.dp)) {
                Button(
                    onClick = {
                        val empty = workout.exercises.filterNot { it.hasData }
                        if (empty.isEmpty()) {
                            confirmFinish = true
                        } else {
                            // Nothing is saved until every exercise has data: show which ones are missing it.
                            highlightEmpty = true
                            emptyNames = empty.map { it.exerciseName }
                            openId = empty.first().id
                            val index = workout.exercises.indexOfFirst { it.id == empty.first().id }
                            scope.launch { listState.animateScrollToItem(itemsBeforeExercises + index) }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Finish workout") }
                OutlinedButton(onClick = { confirmDiscard = true }) { Text("Discard") }
            }
        }
    }

    if (showPicker) {
        ExercisePickerDialog(
            exercises = exercises,
            onCreate = onCreateExercise,
            onPick = { picked ->
                val added = ExerciseLog(WorkoutRepository.newId(), picked.id, picked.name, timed = picked.timed)
                onChange(workout.copy(exercises = workout.exercises + added))
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
    emptyNames?.let { names ->
        AlertDialog(
            onDismissRequest = { emptyNames = null },
            title = { Text("No data entered") },
            text = {
                Text(
                    "Data wasn't entered for " + names.joinToString(", ") +
                        ". Add a set with weight, reps or time to each one (or remove it) before finishing the workout."
                )
            },
            confirmButton = { TextButton(onClick = { emptyNames = null }) { Text("OK") } }
        )
    }
    if (confirmFinish) {
        ConfirmDialog(
            text = "Finish and save this workout?",
            confirmLabel = "Finish",
            onConfirm = { confirmFinish = false; onFinish() },
            onDismiss = { confirmFinish = false }
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            text = "Discard this workout? Nothing from it will be saved.",
            confirmLabel = "Discard",
            onConfirm = { confirmDiscard = false; onDiscard() },
            onDismiss = { confirmDiscard = false }
        )
    }
}

@Composable
private fun ExerciseCard(
    log: ExerciseLog,
    unit: WeightUnit,
    expanded: Boolean,
    missingData: Boolean,
    lastTime: Pair<WorkoutLog, ExerciseLog>?,
    onToggleOpen: () -> Unit,
    onChange: (ExerciseLog) -> Unit,
    onRemove: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        border = if (missingData) BorderStroke(2.dp, MaterialTheme.colorScheme.error) else CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The header is always showing; tapping it opens or closes the exercise.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleOpen).padding(vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(log.exerciseName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                        if (log.done) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Done",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    when {
                        missingData -> Text("No data entered", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        !expanded && log.hasData -> Text(
                            WorkoutText.summarize(log.sets, unit, barLb(log.exerciseName)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Close" else "Open",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExerciseCardBody(log, unit, missingData, lastTime, onChange, onRemove)
                }
            }
        }
    }
}

@Composable
private fun ExerciseCardBody(
    log: ExerciseLog,
    unit: WeightUnit,
    missingData: Boolean,
    lastTime: Pair<WorkoutLog, ExerciseLog>?,
    onChange: (ExerciseLog) -> Unit,
    onRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (missingData) {
                Text(
                    "Data wasn't entered for this exercise. Add a set with weight, reps or time, or remove it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (lastTime != null) {
                val (workout, previous) = lastTime
                Column {
                    Text(
                        "${formatDate(workout.startedAtMillis)}: ${WorkoutText.summarize(previous.sets, unit, barLb(log.exerciseName))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    previous.intensity?.let { intensity ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(12.dp).background(intensity.color(), CircleShape))
                            Text(intensity.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (previous.note.isNotBlank()) {
                        Text("Note: ${previous.note}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            log.sets.forEachIndexed { index, set ->
                // Keyed, so a row's typed text and timer stay with its set when one above is removed.
                key(set.id) {
                    val change = { changed: LoggedSet ->
                        onChange(log.copy(sets = log.sets.map { if (it.id == set.id) changed else it }))
                    }
                    val remove = { onChange(log.copy(sets = log.sets.filterNot { it.id == set.id })) }
                    if (log.timed) TimedSetRow(index, set, change, remove)
                    else SetRow(index, set, unit, barLb(log.exerciseName), change, remove)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onChange(log.copy(sets = log.sets + LoggedSet(WorkoutRepository.newId()))) },
                    modifier = Modifier.weight(1f)
                ) { Text("+ Add set") }
                // Copies the set above (or, for the first set, the same set from last time), so a
                // run of identical sets is one tap each instead of retyping weight and reps.
                val repeatFrom = log.sets.lastOrNull() ?: lastTime?.second?.sets?.firstOrNull()
                OutlinedButton(
                    enabled = repeatFrom != null,
                    onClick = {
                        repeatFrom?.let {
                            val copy = if (log.timed) LoggedSet(WorkoutRepository.newId(), seconds = it.seconds)
                            else LoggedSet(WorkoutRepository.newId(), it.weight, it.reps)
                            onChange(log.copy(sets = log.sets + copy))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Repeat") }
            }

            IntensityPicker(selected = log.intensity, onSelect = { onChange(log.copy(intensity = it)) })

            NoteField(log.note, "Notes") { onChange(log.copy(note = it)) }

            // Only a marker for this session ("I've finished this one"); it isn't kept in the workout's history.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (log.done) {
                    OutlinedButton(onClick = { onChange(log.copy(done = false)) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Done (tap to undo)")
                    }
                } else {
                    Button(onClick = { onChange(log.copy(done = true)) }, modifier = Modifier.weight(1f)) { Text("Mark as done") }
                }
                TextButton(onClick = onRemove) { Text("Remove") }
            }
        }
    }
}

/**
 * A notes box that wraps long text but treats Enter as "done": instead of adding a line break it
 * closes the keyboard and leaves the box.
 */
@Composable
private fun NoteField(value: String, label: String, onChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = { typed ->
            if (typed.contains('\n')) {
                onChange(typed.replace("\n", "").replace("\r", ""))
                focusManager.clearFocus()
            } else {
                onChange(typed)
            }
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SetRow(
    index: Int,
    set: LoggedSet,
    unit: WeightUnit,
    barLb: Double,
    onChange: (LoggedSet) -> Unit,
    onRemove: () -> Unit
) {
    // Local text (rather than deriving from the numbers) so half-typed values like "132." survive.
    // Keyed on the unit too, so switching lb/kg re-renders the stored weight in the new unit.
    var weightText by remember(set.id, unit) { mutableStateOf(set.weight?.let { formatWeight(unit.fromLb(it)) } ?: "") }
    var repsText by remember(set.id) { mutableStateOf(set.reps?.toString() ?: "") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${index + 1}", modifier = Modifier.width(20.dp))
        OutlinedTextField(
            value = weightText,
            onValueChange = { typed ->
                val filtered = filterDecimal(typed)
                weightText = filtered
                onChange(set.copy(weight = filtered.toDoubleOrNull()?.let(unit::toLb)))
            },
            label = { Text("Weight (${unit.symbol})") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        Text("x")
        OutlinedTextField(
            value = repsText,
            onValueChange = { typed ->
                val filtered = typed.filter { it.isDigit() }
                repsText = filtered
                onChange(set.copy(reps = filtered.toIntOrNull()))
            },
            label = { Text("Reps") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRemove) { Text("X") }
    }
    val weight = set.weight
    if (barLb > 0 && weight != null) {
        Text(
            "(${withBarText(weight, barLb, unit)})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 28.dp)
        )
    }
}

/** The set being timed, if any. Kept outside the screen, so closing its card or turning the phone doesn't lose it. */
private object SetTimer {
    var setId by mutableStateOf<String?>(null)
    var startedAt = 0L

    fun elapsedSeconds(): Int = ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
}

/** A set of a timed exercise: type the seconds, or start the stopwatch and stop it when you drop. */
@Composable
private fun TimedSetRow(index: Int, set: LoggedSet, onChange: (LoggedSet) -> Unit, onRemove: () -> Unit) {
    var secondsText by remember(set.id) { mutableStateOf(set.seconds?.toString() ?: "") }
    val running = SetTimer.setId == set.id
    var elapsed by remember(set.id) { mutableStateOf(0) }
    LaunchedEffect(running) {
        while (running) {
            elapsed = SetTimer.elapsedSeconds()
            delay(200)
        }
    }
    val view = LocalView.current
    DisposableEffect(running) {
        if (running) view.keepScreenOn = true
        onDispose { if (running) view.keepScreenOn = false }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${index + 1}", modifier = Modifier.width(20.dp))
        if (running) {
            Text(
                formatSeconds(elapsed),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                val held = SetTimer.elapsedSeconds()
                SetTimer.setId = null
                secondsText = held.toString()
                onChange(set.copy(seconds = held))
            }) { Text("Stop") }
        } else {
            OutlinedTextField(
                value = secondsText,
                onValueChange = { typed ->
                    val filtered = typed.filter { it.isDigit() }.take(5)
                    secondsText = filtered
                    onChange(set.copy(seconds = filtered.toIntOrNull()))
                },
                label = { Text("Seconds" + (set.seconds?.let { "  (${formatSeconds(it)})" } ?: "")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                SetTimer.startedAt = SystemClock.elapsedRealtime()
                elapsed = 0
                SetTimer.setId = set.id
            }) { Text("Time it") }
        }
        TextButton(onClick = {
            if (running) SetTimer.setId = null
            onRemove()
        }) { Text("X") }
    }
}

@Composable
private fun IntensityPicker(selected: Intensity?, onSelect: (Intensity?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("How hard?", style = MaterialTheme.typography.bodySmall)
        Intensity.entries.forEach { intensity ->
            val isSelected = selected == intensity
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelect(if (isSelected) null else intensity) }
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .alpha(if (selected == null || isSelected) 1f else 0.3f)
                        .background(intensity.color(), CircleShape)
                        .border(
                            if (isSelected) 3.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            CircleShape
                        )
                )
                Text(intensity.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// ---------------------------------------------------------------- templates / exercises

@Composable
private fun TemplatesScreen(
    templates: List<WorkoutTemplate>,
    onNew: () -> Unit,
    onEdit: (WorkoutTemplate) -> Unit,
    onReorder: (List<String>) -> Unit
) {
    // Press and hold a template, then drag it up or down. The card just follows the finger while
    // dragging -- nothing else shifts -- and only when it's let go does it move to wherever it was
    // dropped, and the new order is saved. The list is reset from storage whenever that changes.
    var order by remember(templates) { mutableStateOf(templates) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val heights = remember { mutableMapOf<String, Int>() }
    val gap = with(LocalDensity.current) { 8.dp.toPx() }
    val haptics = LocalHapticFeedback.current

    /** Where the dragged card ends up: it moves past a neighbour once it's over halfway across it. */
    fun dropIndex(from: Int): Int {
        var index = from
        var remaining = dragOffset
        while (remaining > 0 && index < order.lastIndex) {
            val step = (heights[order[index + 1].id] ?: 0) + gap
            if (remaining <= step / 2) break
            index++
            remaining -= step
        }
        while (remaining < 0 && index > 0) {
            val step = (heights[order[index - 1].id] ?: 0) + gap
            if (-remaining <= step / 2) break
            index--
            remaining += step
        }
        return index
    }

    fun finishDrag() {
        val id = draggingId
        if (id != null) {
            val from = order.indexOfFirst { it.id == id }
            if (from >= 0) {
                val to = dropIndex(from)
                if (to != from) {
                    order = order.toMutableList().also { it.add(to, it.removeAt(from)) }
                    onReorder(order.map { it.id })
                }
            }
        }
        draggingId = null
        dragOffset = 0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScreenTitle("Templates")
        Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("New template") }
        if (templates.isEmpty()) {
            Text("No templates yet. Make one per workout day (leg day, shoulders...) to start workouts in one tap.")
        } else {
            Text("Press, hold and drag a template, then let go where you want it.", style = MaterialTheme.typography.bodySmall)
        }
        order.forEach { template ->
            val dragging = draggingId == template.id
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (dragging) 1f else 0f)
                    .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                    .alpha(if (dragging) 0.85f else 1f)
                    .onGloballyPositioned { heights[template.id] = it.size.height }
                    .pointerInput(template.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingId = template.id
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                            },
                            onDragEnd = { finishDrag() },
                            onDragCancel = { finishDrag() }
                        )
                    }
                    .clickable { onEdit(template) }
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(template.name, style = MaterialTheme.typography.titleMedium)
                        Text("${template.exerciseIds.size} exercises", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateEditScreen(
    existing: WorkoutTemplate?,
    exercises: List<Exercise>,
    onCreateExercise: suspend (String, Boolean) -> Exercise,
    onSave: (WorkoutTemplate) -> Unit,
    onDelete: (WorkoutTemplate) -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var ids by remember { mutableStateOf(existing?.exerciseIds.orEmpty()) }
    var showPicker by remember { mutableStateOf(false) }
    val byId = exercises.associateBy { it.id }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        item { ScreenTitle(if (existing == null) "New template" else "Edit template") }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Template name (e.g. Leg day)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        itemsIndexed(ids, key = { _, id -> id }) { index, id ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(byId[id]?.name ?: "(deleted exercise)", modifier = Modifier.weight(1f))
                TextButton(
                    enabled = index > 0,
                    onClick = { ids = ids.toMutableList().also { it.add(index - 1, it.removeAt(index)) } }
                ) { Text("Up") }
                TextButton(
                    enabled = index < ids.lastIndex,
                    onClick = { ids = ids.toMutableList().also { it.add(index + 1, it.removeAt(index)) } }
                ) { Text("Down") }
                TextButton(onClick = { ids = ids.filterNot { it == id } }) { Text("X") }
            }
        }
        item {
            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text("+ Add exercise")
            }
        }
        item {
            Button(
                enabled = name.isNotBlank() && ids.isNotEmpty(),
                onClick = {
                    onSave(WorkoutTemplate(existing?.id ?: WorkoutRepository.newId(), name.trim(), ids))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save template") }
        }
        item {
            if (existing != null) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
                ) { Text("Delete template", color = MaterialTheme.colorScheme.error) }
            } else {
                Box(modifier = Modifier.padding(bottom = 24.dp))
            }
        }
    }

    if (confirmDelete && existing != null) {
        ConfirmDialog(
            text = "Delete the template \"${existing.name}\"? Past workouts aren't affected.",
            confirmLabel = "Delete",
            onConfirm = { confirmDelete = false; onDelete(existing) },
            onDismiss = { confirmDelete = false }
        )
    }

    if (showPicker) {
        ExercisePickerDialog(
            exercises = exercises,
            onCreate = onCreateExercise,
            onPick = { picked ->
                if (picked.id !in ids) ids = ids + picked.id
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun ExercisesScreen(
    exercises: List<Exercise>,
    onAdd: (String, Boolean) -> Unit,
    onDelete: (Exercise) -> Unit,
    unused: List<Exercise>,
    onDeleteUnused: (Set<String>) -> Unit,
    onRestoreDefaults: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    // Null until ticked or unticked by hand; until then the name decides ("plank" starts out time-based).
    var timedChoice by remember { mutableStateOf<Boolean?>(null) }
    val newIsTimed = timedChoice ?: looksTimed(newName)
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<Exercise?>(null) }
    var confirmDeleteUnused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle("Exercises")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New exercise") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                enabled = newName.isNotBlank(),
                onClick = { onAdd(newName, newIsTimed); newName = ""; timedChoice = null }
            ) { Text("Add") }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { timedChoice = !newIsTimed }
        ) {
            Checkbox(checked = newIsTimed, onCheckedChange = { timedChoice = it })
            Text("Time-based, like a plank (seconds instead of weight and reps)", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = onRestoreDefaults, modifier = Modifier.fillMaxWidth()) {
            Text("Restore default exercises")
        }
        OutlinedButton(
            onClick = { confirmDeleteUnused = true },
            enabled = unused.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (unused.isEmpty()) "No unused exercises" else "Remove unused exercises (${unused.size})") }
        LazyColumn {
            items(exercises.sortedBy { it.name.lowercase() }, key = { it.id }) { exercise ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.name + if (exercise.timed) "  (time)" else "", modifier = Modifier.weight(1f))
                    TextButton(onClick = { context.startActivity(RankActivity.intent(context, exercise.id)) }) { Text("Rank") }
                    TextButton(onClick = { pendingDelete = exercise }) { Text("Delete") }
                }
                HorizontalDivider()
            }
        }
    }
    if (confirmDeleteUnused) {
        ConfirmDialog(
            text = "Remove ${unused.size} exercises that aren't in any workout or template?\n\n" +
                unused.map { it.name }.sorted().joinToString(", ") +
                "\n\nDefault exercises can be restored later.",
            confirmLabel = "Remove",
            onConfirm = { onDeleteUnused(unused.map { it.id }.toSet()); confirmDeleteUnused = false },
            onDismiss = { confirmDeleteUnused = false }
        )
    }
    pendingDelete?.let { exercise ->
        ConfirmDialog(
            text = "Delete \"${exercise.name}\"? Past workouts keep their record of it. Default exercises can be restored later.",
            confirmLabel = "Delete",
            onConfirm = { onDelete(exercise); pendingDelete = null },
            onDismiss = { pendingDelete = null }
        )
    }
}

/** Search the database; if what's typed doesn't exist yet, it can be created right there. */
@Composable
private fun ExercisePickerDialog(
    exercises: List<Exercise>,
    onCreate: suspend (String, Boolean) -> Exercise,
    onPick: (Exercise) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val matches = exercises.filter { it.name.contains(query.trim(), ignoreCase = true) }
        .sortedBy { it.name.lowercase() }
    val canCreate = query.isNotBlank() && exercises.none { it.name.equals(query.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search or type a new one") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    if (canCreate) {
                        item {
                            // The likelier kind first, going by the name.
                            val likely = looksTimed(query)
                            Column {
                                listOf(likely, !likely).forEach { timed ->
                                    TextButton(
                                        onClick = { scope.launch { onPick(onCreate(query, timed)) } },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Create \"${query.trim()}\"" + if (timed) " (time-based)" else " (weight and reps)") }
                                }
                            }
                        }
                    }
                    items(matches, key = { it.id }) { exercise ->
                        Text(
                            exercise.name,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(exercise) }.padding(vertical = 12.dp)
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------------------------------------------------------------- history

@Composable
private fun HistoryScreen(
    history: List<WorkoutLog>,
    numbers: Map<String, Int>,
    onOpen: (WorkoutLog) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDeleteAll: () -> Unit
) {
    var confirmDeleteAll by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle("History")
        if (history.isEmpty()) Text("No finished workouts yet.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onExport) { Text("Export") }
            Button(onClick = onImport) { Text("Import") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (history.isNotEmpty()) {
                item {
                    OutlinedButton(
                        onClick = { confirmDeleteAll = true },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) { Text("Remove All Workouts", color = MaterialTheme.colorScheme.error) }
                }
            }
            items(history, key = { it.id }) { workout ->
                OutlinedCard(modifier = Modifier.fillMaxWidth().clickable { onOpen(workout) }) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(workoutHeading(workout, numbers.getValue(workout.id)), style = MaterialTheme.typography.titleMedium)
                        Text(formatDateTime(workout.startedAtMillis), style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${workout.exercises.size} exercises, ${workout.exercises.sumOf { it.sets.size }} sets",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
    if (confirmDeleteAll) {
        ConfirmDialog(
            text = "Are you sure you want to remove all ${history.size} workouts? This can't be undone.",
            confirmLabel = "Remove All",
            onConfirm = { confirmDeleteAll = false; onDeleteAll() },
            onDismiss = { confirmDeleteAll = false }
        )
    }
}

@Composable
private fun HistoryDetailScreen(workout: WorkoutLog, number: Int, unit: WeightUnit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var copied by remember(workout.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column {
                ScreenTitle(workoutHeading(workout, number))
                Text(formatDateTime(workout.startedAtMillis), style = MaterialTheme.typography.bodySmall)
                if (workout.note.isNotBlank()) {
                    Text("Notes: ${workout.note}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(WorkoutText.format(workout, number, unit)))
                    copied = true
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (copied) "Copied!" else "Copy as text") }
        }
        items(workout.exercises, key = { it.id }) { log ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(log.exerciseName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        log.intensity?.let { intensity ->
                            Box(modifier = Modifier.size(14.dp).background(intensity.color(), CircleShape))
                            Text(intensity.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    log.sets.forEachIndexed { index, set ->
                        Text("${index + 1}.  ${formatSet(set, unit, barLb(log.exerciseName))}")
                    }
                    if (log.note.isNotBlank()) Text("Note: ${log.note}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { confirmDelete = true },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            ) { Text("Delete workout", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            text = "Delete this workout from your history?",
            confirmLabel = "Delete",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ---------------------------------------------------------------- helpers

@Composable
private fun ConfirmDialog(text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * The last [limit] distinct templates used, newest first, each with when it was last used. Matches
 * by the id stored on the workout, falling back to the template's name for workouts saved before
 * ids were recorded; templates that have since been deleted are skipped.
 */
private fun recentTemplates(history: List<WorkoutLog>, templates: List<WorkoutTemplate>, limit: Int = 5): List<Pair<WorkoutTemplate, Long>> {
    val seen = mutableSetOf<String>()
    val result = mutableListOf<Pair<WorkoutTemplate, Long>>()
    for (workout in history.sortedByDescending { it.startedAtMillis }) {
        val template = templates.firstOrNull { it.id == workout.templateId }
            ?: templates.firstOrNull { workout.templateId == null && it.name == workout.templateName }
            ?: continue
        if (seen.add(template.id)) result += template to workout.startedAtMillis
        if (result.size == limit) break
    }
    return result
}

/**
 * How a finished workout is titled in History: just its number ("156"), plus the template's name
 * ("157 | Day 3 - Deadlift") when it was started from one. Imported workouts and ones started
 * without a template have only a generic name ("Workout 156"), which adds nothing.
 */
private fun workoutHeading(workout: WorkoutLog, number: Int): String {
    val name = workout.templateName.trim()
    val generic = name.isEmpty() || name.equals("Workout", ignoreCase = true) || Regex("""(?i)workout \d+""").matches(name)
    return if (generic) "$number" else "$number | $name"
}

/**
 * The most recent finished workout started from template [templateId], paired with its workout note
 * when it left one (null if there was no earlier workout, or it had no note).
 */
private fun lastNoteForTemplate(history: List<WorkoutLog>, templateId: String?): Pair<WorkoutLog, String>? {
    if (templateId == null) return null
    val previous = history.filter { it.templateId == templateId }.maxByOrNull { it.startedAtMillis } ?: return null
    return previous.note.takeIf { it.isNotBlank() }?.let { previous to it }
}

/** Most recent finished workout that has real data (sets or a note) for this exercise. */
private fun lastTimeFor(history: List<WorkoutLog>, exerciseId: String): Pair<WorkoutLog, ExerciseLog>? =
    history.firstNotNullOfOrNull { workout ->
        workout.exercises
            .firstOrNull { log ->
                log.exerciseId == exerciseId &&
                    (log.hasData || log.note.isNotBlank())
            }
            ?.let { workout to it }
    }

internal fun formatSet(set: LoggedSet, unit: WeightUnit, barLb: Double = 0.0): String =
    set.seconds?.let(::formatSeconds) ?: "${set.weight?.let { formatLoad(it, barLb, unit) } ?: "?"} x ${set.reps ?: "?"}"

/** Up to 2 decimals, no trailing zeros ("135", "132.5", "61.23") -- stored lb converted to kg
 * rarely lands on a clean number. */
internal fun formatWeight(weight: Double): String =
    String.format(Locale.US, "%.2f", weight).trimEnd('0').trimEnd('.')

/** "48,250 lb" -- whole units with thousands separators. */
private fun formatVolume(value: Double, unit: WeightUnit): String =
    String.format(Locale.US, "%,.0f %s", value, unit.symbol)

/**
 * Digits with at most one decimal point (a decimal comma counts as the point), and an optional
 * leading minus -- weights are negative for assisted exercises. Keyboards send the minus as a
 * hyphen, a minus sign or an en dash, so all three are accepted.
 */
private fun filterDecimal(text: String): String {
    var seenDot = false
    return buildString {
        for (c in text) {
            if (c.isDigit()) append(c)
            else if ((c == '.' || c == ',') && !seenDot) {
                append('.')
                seenDot = true
            } else if ((c == '-' || c == '−' || c == '–') && isEmpty()) {
                append('-')
            }
        }
    }
}

internal fun formatDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

private fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
