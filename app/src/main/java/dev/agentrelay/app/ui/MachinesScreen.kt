package dev.agentrelay.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.Fleet
import dev.agentrelay.app.data.Machine
import dev.agentrelay.app.data.Plan
import dev.agentrelay.app.data.agentLabel
import dev.agentrelay.app.data.planState
import kotlinx.coroutines.launch

/** Each machine, what it is signed in to, and how the plans behind those sign-ins are doing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MachinesScreen(onBack: () -> Unit, initial: Fleet? = null) {
    val scope = rememberCoroutineScope()
    var fleet by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    suspend fun load() {
        try { fleet = Relay.client().machines(); error = null } catch (e: java.io.IOException) { error = Relay.friendly(e) }
    }
    if (initial == null) LaunchedEffect(Unit) { load() }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text("Machines") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        PullToRefreshBox(refreshing, onRefresh = { scope.launch { refreshing = true; load(); refreshing = false } },
            Modifier.padding(pad).fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()) {
                error?.let { item { Banner(it, null, null) } }
                val f = fleet
                if (f == null) {
                    if (error == null) item { Muted("Loading…", Modifier.padding(8.dp)) }
                    return@LazyColumn
                }
                if (f.machines.isEmpty()) item {
                    Panel {
                        Text("No machines yet", style = MaterialTheme.typography.titleMedium)
                        Muted("Add one from the dashboard, under Machines.")
                    }
                }
                items(f.machines, key = { "m" + it.name }) { MachineCard(it) }
                if (f.plans.isNotEmpty()) {
                    item { SectionTitle("Plans") }
                    item { Muted("Machines signed in to the same plan share its limits.") }
                    items(f.plans, key = { "p" + it.adapter + it.account }) { plan ->
                        PlanCard(plan) {
                            scope.launch {
                                try { Relay.client().resumePlan(plan.adapter); load() } catch (e: java.io.IOException) { error = Relay.friendly(e) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MachineCard(machine: Machine) {
    val s = LocalStatus.current
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(machine.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Chip(if (machine.live) "Online" else "Offline", if (machine.live) s.ok else s.muted, if (machine.live) s.okSoft else null)
        }
        if (machine.live) Muted(if (machine.busy == 0) "Free" else "Running ${machine.busy} of ${machine.slots}")
        machine.agents.forEach { agent ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(agent.label, style = MaterialTheme.typography.bodyLarge)
                    Muted(agent.account, maxLines = 1)
                }
                if (agent.state == "ready") Chip(agent.status, s.ok, s.okSoft) else Chip(agent.status, s.warn, s.warnSoft)
            }
            if (agent.signedOut) Muted(
                if (agent.onPlan) "On ${machine.name}, run relay-worker login --config worker.json --adapter ${agent.name}"
                else "Check its key on ${machine.name}.")
        }
    }
}

@Composable
private fun PlanCard(plan: Plan, onResume: () -> Unit) {
    val s = LocalStatus.current
    Panel {
        Text(plan.account, style = MaterialTheme.typography.titleMedium)
        Muted("${agentLabel(plan.adapter)} · ${plan.machines.joinToString(", ")}")
        Spacer(Modifier.height(6.dp))
        Text(planState(plan.state), style = MaterialTheme.typography.bodyMedium,
            color = when (plan.state) { "ok" -> s.ok; "stopped" -> s.bad; else -> s.warn })
        Muted("${plan.running} running now · ${plan.runs} ${if (plan.runs == 1) "run" else "runs"} in the last 5 hours")
        if (plan.state == "stopped" && plan.mine) TextButton(onClick = onResume, contentPadding = PaddingValues(0.dp)) {
            Text("Resume after sorting it out with the provider")
        }
    }
}
