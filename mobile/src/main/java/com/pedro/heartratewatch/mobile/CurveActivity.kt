package com.pedro.heartratewatch.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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

/** Which way your spine curves, shown on a drawing of your back, and the exercises you've added yourself. */
class CurveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PipBoyTheme { CurveScreen() } }
    }
}

@Composable
private fun CurveScreen() {
    val context = LocalContext.current
    val repository = remember { StretchRepository(context.applicationContext) }
    val loaded by repository.stateFlow.collectAsStateWithLifecycle(initialValue = null)
    val back = rememberSystemBack()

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
                    "My Back",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }
            loaded?.let { state ->
                CurveSetting(state.curve, repository)
                HorizontalDivider()
                OwnExercises(state.ownExercises, repository)
            }
            Text("", modifier = Modifier.padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun CurveSetting(saved: Curve, repository: StretchRepository) {
    val scope = rememberCoroutineScope()
    // What's picked is previewed on the drawing, and only takes effect once saved.
    var draft by remember(saved) { mutableStateOf(saved) }
    var confirm by remember { mutableStateOf(false) }

    Text("My curve", style = MaterialTheme.typography.titleMedium)
    Text(
        "Enter this only as a doctor or physiotherapist described it, as your own left and right. " +
            "Working the wrong side could make a curve worse. Leave it on None if you're not sure.",
        style = MaterialTheme.typography.bodySmall
    )
    CurveDiagram(draft)
    SideChoice("Upper back bulges to", draft.upper) { draft = draft.copy(upper = it) }
    SideChoice("Lower back bulges to", draft.lower) { draft = draft.copy(lower = it) }
    if (draft.isSet) {
        fun after(cue: String) = cue.replaceFirstChar { it.lowercase() }
        Text("Breathe in: ${after(CurveWork.inhaleCue(draft))}.", style = MaterialTheme.typography.bodyMedium)
        Text("Breathe out: ${after(CurveWork.exhaleCue(draft))}.", style = MaterialTheme.typography.bodyMedium)
    }
    Button(
        // Clearing a curve needs no second thought; entering one does.
        onClick = { if (draft.isSet) confirm = true else scope.launch { repository.setCurve(draft) } },
        enabled = draft != saved,
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (draft != saved) "Save curve" else "Saved") }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Check your sides") },
            text = {
                Text(
                    "${draft.describe()}\n\nThose are your own left and right, as a doctor or physiotherapist told you? " +
                        "Your daily breathing and strengthening will follow them."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch { repository.setCurve(draft) }
                }) { Text("Yes, save") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

/** Left, none or right for one half of the back. */
@Composable
private fun SideChoice(label: String, selected: Side?, onSelect: (Side?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(Side.LEFT, null, Side.RIGHT).forEach { option ->
                Choice(option?.label ?: "None", option == selected, Modifier.weight(1f)) { onSelect(option) }
            }
        }
    }
}

@Composable
private fun Choice(label: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (chosen) Button(onClick = onClick, modifier = modifier) { Text(label) }
    else OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
}

@Composable
private fun OwnExercises(exercises: List<OwnExercise>, repository: StretchRepository) {
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<OwnExercise?>(null) }

    Text("My exercises", style = MaterialTheme.typography.titleMedium)
    Text(
        "Exercises your physiotherapist gave you. They're part of your routine every day.",
        style = MaterialTheme.typography.bodySmall
    )
    exercises.forEach { exercise ->
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                    val amount = if (exercise.byBreaths) "${exercise.amount} breaths" else "${exercise.amount} s"
                    val sides = if (exercise.sides == OwnSides.NONE) "" else "  |  ${exercise.sides.label}"
                    Text(amount + sides, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (exercise.how.isNotBlank()) Text(exercise.how, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { deleting = exercise }) { Text("Delete") }
            }
        }
    }
    OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Add exercise") }

    if (adding) {
        AddExerciseDialog(
            onAdd = { adding = false; scope.launch { repository.addOwnExercise(it) } },
            onDismiss = { adding = false }
        )
    }
    deleting?.let { exercise ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text("Delete \"${exercise.name}\" from your routine?") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { repository.deleteOwnExercise(exercise.id) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AddExerciseDialog(onAdd: (OwnExercise) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var how by remember { mutableStateOf("") }
    var sides by remember { mutableStateOf(OwnSides.NONE) }
    var byBreaths by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("30") }
    val limit = if (byBreaths) 40 else 600
    val amount = amountText.toIntOrNull()?.takeIf { it in 1..limit }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add exercise") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = how, onValueChange = { how = it }, label = { Text("How to do it") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Side", style = MaterialTheme.typography.titleSmall)
                OwnSides.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { option -> Choice(option.label, option == sides, Modifier.weight(1f)) { sides = option } }
                    }
                }
                Text("Counted in", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Seconds", !byBreaths, Modifier.weight(1f)) { byBreaths = false; amountText = "30" }
                    Choice("Breaths", byBreaths, Modifier.weight(1f)) { byBreaths = true; amountText = "${CurveWork.BREATHS}" }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { typed -> amountText = typed.filter { it.isDigit() }.take(3) },
                    label = { Text((if (byBreaths) "Breaths" else "Seconds") + if (sides == OwnSides.EACH) " each side" else "") },
                    isError = amount == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && amount != null,
                onClick = {
                    onAdd(
                        OwnExercise(
                            "own_" + WorkoutRepository.newId(), name.trim(), how.trim(), sides, amount ?: return@TextButton, byBreaths
                        )
                    )
                }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
