package dev.agentrelay.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.FeedItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The inbox. What needs you comes first; everything else is a glance. Live while on screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpen: (String) -> Unit, onSettings: () -> Unit, onMachines: () -> Unit = {}, live: Boolean = true) {
    val activity = LocalContext.current as FragmentActivity
    val feed by Relay.feed.collectAsState()
    val error by Relay.error.collectAsState()
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (live) LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { Relay.refresh(); delay(4000) }
        }
    }
    val tell: (String) -> Unit = { scope.launch { snack.showSnackbar(it) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(28); Spacer(Modifier.width(10.dp)); Text("Agent Relay", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { composing = true }, icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New task") }, containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary)
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        PullToRefreshBox(refreshing, onRefresh = {
            scope.launch { refreshing = true; Relay.refresh(); refreshing = false }
        }, Modifier.padding(pad).fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                error?.let { item { Banner(it, null, null) } }
                val f = feed
                if (f == null) {
                    if (error == null) item { Muted("Loading…", Modifier.padding(24.dp)) }
                    return@LazyColumn
                }
                if (f.paused) item {
                    Banner("Paused. No new work goes out.", "Resume") {
                        scope.launch { runCatching { Relay.client().pause(false) }.onFailure { tell(Relay.friendly(it)) }; Relay.refresh() }
                    }
                }
                if (f.signedOut.isNotEmpty()) item {
                    Banner("Signed out: ${f.signedOut.joinToString(", ")}. It gets no work until you sign in again.", "Show", onMachines)
                }
                item { Summary(f.needsYou.size, f.active.size, f.machinesLive, onMachines) }
                if (f.needsYou.isNotEmpty()) {
                    item { SectionTitle("Needs you", f.needsYou.size) }
                    items(f.needsYou, key = { "n" + it.id }) { NeedsYouCard(activity, it, onOpen, tell) }
                }
                if (f.active.isNotEmpty()) {
                    item { SectionTitle("Working now", f.active.size) }
                    items(f.active, key = { "a" + it.id }) { ActiveCard(it, onOpen) }
                }
                if (f.needsYou.isEmpty() && f.active.isEmpty()) item { AllQuiet { composing = true } }
                if (f.recent.isNotEmpty()) {
                    item { SectionTitle("Recent") }
                    items(f.recent, key = { "r" + it.id }) { RecentRow(it, onOpen) }
                }
            }
        }
    }
    if (composing) NewTaskSheet(onDismiss = { composing = false }, onCreated = { id -> composing = false; tell("Task created"); onOpen(id) })
}

@Composable
private fun Summary(needs: Int, active: Int, machines: Int, onMachines: () -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(
            when {
                needs > 0 -> if (needs == 1) "1 task needs you" else "$needs tasks need you"
                active > 0 -> "Your agents are working"
                else -> "All caught up"
            }, style = MaterialTheme.typography.headlineMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Muted("$active working ·")
            TextButton(onClick = onMachines, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("$machines ${if (machines == 1) "machine" else "machines"} online")
            }
        }
    }
}

@Composable
private fun NeedsYouCard(activity: FragmentActivity, item: FeedItem, onOpen: (String) -> Unit, tell: (String) -> Unit) {
    Panel(Modifier.animateContentSize(), onClick = { onOpen(item.id) }) {
        StatusDot(item.status)
        Spacer(Modifier.height(6.dp))
        Text(item.objective, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(item.project)
            item.kind?.let { Chip(it) }
            item.effort?.let { EffortChip(it) }
            item.agent?.let { Chip(it) }
        }
        if (item.status == "awaiting_approval") {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { approve(activity, item.id, item.digest, item.objective, item.needsPasskey, tell) },
                    Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text(if (item.needsPasskey) "Use passkey" else "Approve", maxLines = 1)
                }
                OutlinedButton(onClick = { reject(activity, item.id, item.digest, tell) }, Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)) { Text("Reject") }
            }
        } else if (item.line.isNotBlank()) {
            Spacer(Modifier.height(6.dp)); Muted(item.line, maxLines = 2)
        }
    }
}

@Composable
private fun ActiveCard(item: FeedItem, onOpen: (String) -> Unit) {
    Panel(onClick = { onOpen(item.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(item.status); Spacer(Modifier.weight(1f))
            Muted(listOfNotNull(item.agent, item.machine?.let { "on $it" }).joinToString(" "), maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(item.objective, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.line.isNotBlank()) { Spacer(Modifier.height(4.dp)); Muted(item.line, maxLines = 1) }
        if (item.status == "running") {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
private fun RecentRow(item: FeedItem, onOpen: (String) -> Unit) {
    Panel(onClick = { onOpen(item.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.objective, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Muted(item.project, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp)); StatusDot(item.status)
        }
    }
}

@Composable
private fun AllQuiet(onNew: () -> Unit) {
    Panel {
        Text("All quiet", style = MaterialTheme.typography.titleMedium)
        Muted("Nothing is waiting on you and no agent is busy. Give them something to do.")
        TextButton(onClick = onNew, contentPadding = PaddingValues(0.dp)) { Text("Start a task") }
    }
}

@Composable
fun Banner(text: String, action: String?, onAction: (() -> Unit)?) {
    val s = LocalStatus.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(s.warnSoft).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.PauseCircle, null, tint = s.warn); Spacer(Modifier.width(10.dp))
        Text(text, Modifier.weight(1f), color = s.warn, style = MaterialTheme.typography.bodyMedium)
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}
