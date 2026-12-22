package dev.agentrelay.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.arr
import dev.agentrelay.app.data.int
import dev.agentrelay.app.data.obj
import dev.agentrelay.app.data.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One task: what it is, why it went where it went, what happened, and the one action that matters now. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen(id: String, autoApprove: Boolean, onBack: () -> Unit) {
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var read by remember { mutableStateOf<JsonObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    val tell: (String) -> Unit = { scope.launch { snack.showSnackbar(it) } }
    suspend fun load() {
        runCatching { Relay.client().plan(id) }.fold({ read = it; error = null }, { error = Relay.friendly(it) })
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(id) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { load(); delay(3000) } } }

    val r = read
    val task = r?.get("task").obj()
    val status = r?.str("status") ?: ""
    val digest = r?.str("digest") ?: ""
    val restricted = task.str("classification") == "restricted"
    // Approve tapped on a notification: go straight to the fingerprint check once the task has loaded.
    LaunchedEffect(r != null, autoApprove) {
        if (autoApprove && !asked && status == "awaiting_approval") {
            asked = true
            approve(activity, id, digest, task.str("objective") ?: "", restricted) { tell(it); scope.launch { load() } }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(title = { }, navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (r != null) ActionBar(status, restricted,
                onApprove = { approve(activity, id, digest, task.str("objective") ?: "", restricted) { tell(it); scope.launch { load() } } },
                onReject = { reject(activity, id, digest) { tell(it); scope.launch { load() } } },
                onStop = { confirmStop = true })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            error?.let { Banner(it, null, null) }
            if (r == null) { Muted("Loading…"); return@Column }
            StatusDot(status)
            Text(task.str("objective") ?: "", style = MaterialTheme.typography.titleLarge)
            Meta(task.str("project"), task.str("mode"), task.str("classification")?.replace('_', ' '))
            if (status == "running") LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)

            val plan = r["plan"].obj()
            val routing = plan["routing"].obj()
            Panel {
                Text("Why this agent", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    routing.str("kind")?.let { Chip(it) }
                    routing["ladder"].arr().mapNotNull { (it as? JsonPrimitive)?.content }.forEachIndexed { i, e ->
                        if (i > 0) Muted("›"); EffortChip(e)
                    }
                }
                routing.int("difficulty")?.let { Spacer(Modifier.height(6.dp)); Muted("Difficulty $it of 100") }
                Spacer(Modifier.height(6.dp))
                val who = listOfNotNull(plan.str("adapter"), plan.str("worker_id")?.let { "on $it" }).joinToString(" ")
                Text(who.ifEmpty { "No agent picked yet" }, style = MaterialTheme.typography.bodyLarge)
                plan.str("reason")?.let { Spacer(Modifier.height(4.dp)); Muted(it) }
            }

            val events = r["events"].arr().map { it.obj() }
            Panel {
                Text("Activity", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (events.isEmpty()) Muted("Nothing yet. Updates appear here as soon as an agent starts.")
                events.takeLast(30).forEach { e -> EventRow(e) }
            }

            if (status == "running") Steer(id, tell)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmStop) AlertDialog(
        onDismissRequest = { confirmStop = false },
        title = { Text("Stop this task?") },
        text = { Text("The agent stops now. Work it already finished is kept.") },
        confirmButton = { TextButton(onClick = {
            confirmStop = false
            scope.launch {
                runCatching { Relay.client().stop(id, digest) }.fold({ tell("Stopped") }, { tell(Relay.friendly(it)) }); load()
            }
        }) { Text("Stop", color = LocalStatus.current.bad) } },
        dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
    )
}

@Composable
private fun EventRow(e: JsonObject) {
    val s = LocalStatus.current
    val type = e.str("type") ?: ""
    val color = when (type) { "failure" -> s.bad; "result" -> s.ok; else -> s.info }
    val text = e.str("progress") ?: e["failure"].obj().let { f -> f.str("category")?.let { "$it: ${f.str("detail") ?: ""}" } }
        ?: e["result"].obj().str("outcome") ?: type
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column { Text(text, style = MaterialTheme.typography.bodyMedium); e.str("sent_at")?.let { Muted(it.take(19).replace('T', ' ')) } }
    }
}

@Composable
private fun Steer(id: String, tell: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    Panel {
        Text("Steer", style = MaterialTheme.typography.titleMedium)
        Muted("A short note to the agent while it works.")
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(text, { if (it.length <= 500) text = it }, Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. don't touch the lockfile") },
            trailingIcon = {
                IconButton(enabled = text.isNotBlank(), onClick = {
                    val note = text.trim(); text = ""
                    scope.launch { runCatching { Relay.client().steer(id, note) }.fold({ tell("Sent") }, { tell(Relay.friendly(it)) }) }
                }) { Icon(Icons.AutoMirrored.Outlined.Send, "Send") }
            })
    }
}

@Composable
private fun ActionBar(status: String, restricted: Boolean, onApprove: () -> Unit, onReject: () -> Unit, onStop: () -> Unit) {
    val stoppable = status in setOf("queued", "running", "awaiting_approval")
    if (status != "awaiting_approval" && !stoppable) return
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (status == "awaiting_approval") {
            Button(onClick = onApprove, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp)) {
                Text(if (restricted) "Approve with passkey" else "Approve")
            }
            OutlinedButton(onClick = onReject, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(12.dp)) { Text("Reject") }
        } else {
            OutlinedButton(onClick = onStop, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
                Text("Stop task", color = LocalStatus.current.bad)
            }
        }
    }
}
