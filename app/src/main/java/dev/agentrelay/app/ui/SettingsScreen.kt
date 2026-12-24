package dev.agentrelay.app.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.isUnprotected
import dev.agentrelay.app.notify.Notifier
import dev.agentrelay.app.notify.Push
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onMachines: () -> Unit, onSignedOut: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feed by Relay.feed.collectAsState()
    var notifications by remember { mutableStateOf(Relay.session.notifications) }
    var push by remember { mutableStateOf(Relay.session.push) }
    val pushProblem = remember(push) { Relay.session.pushProblem }
    var needsPushApp by remember { mutableStateOf(false) }
    var confirmUnpair by remember { mutableStateOf(false) }
    val hub = Relay.session.hub ?: ""
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifications = granted; Relay.session.notifications = granted
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text("Settings") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                SwitchRow("Run approved work", if (feed?.paused == true) "Paused: no new work goes out" else "Approved tasks go to your machines",
                    checked = feed?.paused == false) { on -> scope.launch { runCatching { Relay.client().pause(!on) }; Relay.refresh() } }
            }
            Panel {
                SwitchRow("Notifications", "Approvals and finished tasks", notifications) { on ->
                    if (on && Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { notifications = on; Relay.session.notifications = on }
                }
                if (notifications) {
                    Spacer(Modifier.height(12.dp))
                    SwitchRow("Instant alerts", when {
                        push && pushProblem != null -> "The hub refused the push address: $pushProblem. Checking every 15 minutes instead"
                        push -> "Alerts arrive within seconds, through your push app"
                        else -> "Off: the app checks every 15 minutes. Needs a push app such as ntfy"
                    }, push) { on ->
                        if (!on) { Push.disable(context); push = false; needsPushApp = false }
                        else if (!Push.available(context)) needsPushApp = true
                        else (context as? Activity)?.let { Push.enable(it) { ok -> push = ok } }
                    }
                    if (needsPushApp) {
                        Muted("Install ntfy, open it once, then turn this on again. It keeps the connection open, so no Google account is needed.")
                        TextButton(onClick = { openInTab(context, "https://ntfy.sh/docs/subscribe/phone/") }) { Text("Get ntfy") }
                    }
                }
            }
            Panel {
                Text("Hub", style = MaterialTheme.typography.titleMedium)
                Muted(hub)
                if (isUnprotected(hub)) {
                    Spacer(Modifier.width(4.dp))
                    Text("Not encrypted. Use a tailnet name (tailscale serve) or https so your token can't be read on the network.",
                        color = LocalStatus.current.warn, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onMachines) { Text("Machines and sign-ins") }
                TextButton(onClick = { openInTab(context, "$hub/dashboard/") }) { Text("Open the full dashboard") }
            }
            Panel {
                Text("This phone", style = MaterialTheme.typography.titleMedium)
                Muted("Approving a task asks for your fingerprint or screen lock. Restricted tasks also need your passkey.")
                TextButton(onClick = { confirmUnpair = true }) { Text("Unpair this phone", color = LocalStatus.current.bad) }
            }
            Muted("Agent Relay 0.2.0", Modifier.padding(top = 8.dp))
        }
    }
    if (confirmUnpair) AlertDialog(
        onDismissRequest = { confirmUnpair = false },
        title = { Text("Unpair this phone?") },
        text = { Text("You'll need to scan a new QR code to connect again. To cut access from another device, revoke it in the dashboard's Settings.") },
        confirmButton = { TextButton(onClick = {
            confirmUnpair = false
            scope.launch {
                // While this phone can still sign in: the hub should forget where to push.
                if (Relay.session.push) withTimeoutOrNull(4000) { runCatching { Relay.client().pushAddress(null) } }
                Push.disable(context); Relay.signOut(); Notifier.cancel(context); onSignedOut()
            }
        }) { Text("Unpair", color = LocalStatus.current.bad) } },
        dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("Cancel") } },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Muted(subtitle) }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
