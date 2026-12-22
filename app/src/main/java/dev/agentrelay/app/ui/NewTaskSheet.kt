package dev.agentrelay.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.Access
import dev.agentrelay.app.data.arr
import dev.agentrelay.app.data.int
import dev.agentrelay.app.data.obj
import dev.agentrelay.app.data.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Start a task in seconds: say what you want, and Auto picks the type, effort and agent. The keyboard's mic
 * works for dictation. Everything else has a sensible default and hides under "More options".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewTaskSheet(onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = remember { FocusRequester() }
    var objective by remember { mutableStateOf("") }
    var project by remember { mutableStateOf(Relay.session.lastProject ?: "") }
    val projects = remember { mutableStateListOf<String>() }
    val agents = remember { mutableStateListOf<String>() }
    val chosen = remember { mutableStateListOf<String>() }
    var access by remember { mutableStateOf(Access.EDIT) }
    var more by remember { mutableStateOf(false) }
    var budget by remember { mutableStateOf("3") }
    var preview by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        runCatching { Relay.client().fleet() }.onSuccess { fleet ->
            val workers = fleet["workers"].arr().map { it.obj() }
            projects.addAll(workers.flatMap { w -> w["projects"].arr().mapNotNull { (it as? JsonPrimitive)?.content } }.distinct().sorted())
            agents.addAll(workers.flatMap { w -> w["adapters"].arr().mapNotNull { it.obj().str("adapter") } }.distinct())
            chosen.addAll(agents.filter { it in setOf("claude-code", "codex") }.ifEmpty { agents })
            if (project.isBlank() || project !in projects) project = projects.firstOrNull() ?: ""
        }
    }

    fun draft(): JsonObject = buildJsonObject {
        put("schema_version", 1); put("project", project); put("objective", objective.trim())
        put("mode", "assisted"); put("classification", "standard")
        putJsonArray("allowed_adapters") { chosen.forEach { add(JsonPrimitive(it)) } }
        putJsonArray("allowed_actions") { access.actions.forEach { add(JsonPrimitive(it)) } }
        putJsonObject("limits") { put("max_attempts", 2); put("wall_seconds", 900); put("max_cost_usd", budget.toDoubleOrNull() ?: 0.0) }
    }

    // A live, plain-words preview of what Auto will do, like the dashboard's composer.
    LaunchedEffect(objective, project, access, chosen.toList(), budget) {
        if (objective.isBlank() || project.isBlank()) { preview = null; return@LaunchedEffect }
        delay(400)
        val d = draft()
        val body = buildJsonObject {
            d.forEach { (k, v) -> if (k !in setOf("schema_version", "mode", "limits")) put(k, v) }
            put("max_attempts", 2); put("max_cost_usd", budget.toDoubleOrNull() ?: 0.0)
        }
        preview = runCatching { Relay.client().classify(body) }.fold({ res ->
            val routing = res["routing"].obj()
            val ladder = routing["ladder"].arr().mapNotNull { (it as? JsonPrimitive)?.content }
            val pair = res["pairs"].arr().firstOrNull()?.obj()
            val kind = routing.str("kind") ?: "task"
            val start = ladder.firstOrNull()?.let { "starts at $it effort" } ?: ""
            val goes = pair?.let { "goes to ${it.str("adapter")} on ${it.str("worker_id")}" } ?: (res.str("reason") ?: "no agent can take it right now")
            "Looks like a $kind (difficulty ${routing.int("difficulty") ?: "?"}), $start, $goes."
        }, { null })
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("New task", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(objective, { if (it.length <= 2000) objective = it }, Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("What should the agents do? Name the file or the failing test if you know it.") },
                minLines = 3, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            preview?.let { Panel { Muted(it) } }
            if (projects.isNotEmpty()) {
                Text("Project", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    projects.forEach { p -> FilterChip(selected = p == project, onClick = { project = p }, label = { Text(p) }) }
                }
            } else {
                OutlinedTextField(project, { project = it.lowercase().trim() }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Project") })
            }
            Text("What agents may do", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Access.entries.forEachIndexed { i, a ->
                    SegmentedButton(selected = access == a, onClick = { access = a },
                        shape = SegmentedButtonDefaults.itemShape(i, Access.entries.size)) { Text(a.label, maxLines = 1) }
                }
            }
            TextButton(onClick = { more = !more }) { Text(if (more) "Fewer options" else "More options") }
            if (more) {
                if (agents.isNotEmpty()) {
                    Text("Agents allowed", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        agents.forEach { a ->
                            FilterChip(selected = a in chosen, onClick = { if (a in chosen) chosen.remove(a) else chosen.add(a) }, label = { Text(a) })
                        }
                    }
                }
                OutlinedTextField(budget, { budget = it.filter { c -> c.isDigit() || c == '.' }.take(6) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Budget (USD)") }, supportingText = { Text("0 means only subscription runs") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            error?.let { Text(it, color = LocalStatus.current.bad) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted("You'll approve it before anything runs.", Modifier.weight(1f))
                Button(
                    enabled = !busy && objective.isNotBlank() && project.isNotBlank() && chosen.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        busy = true; error = null
                        scope.launch {
                            runCatching { Relay.client().create(draft()) }.fold({
                                Relay.session.lastProject = project
                                Relay.refresh()
                                onCreated(it.str("task_id") ?: "")
                            }, { error = Relay.friendly(it) })
                            busy = false
                        }
                    },
                ) { Text(if (busy) "Creating…" else "Create") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
