package dev.agentrelay.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.agentrelay.app.data.PairingLink
import dev.agentrelay.app.notify.Notifier
import dev.agentrelay.app.ui.HomeScreen
import dev.agentrelay.app.ui.MachinesScreen
import dev.agentrelay.app.ui.PairScreen
import dev.agentrelay.app.ui.RelayTheme
import dev.agentrelay.app.ui.SettingsScreen
import dev.agentrelay.app.ui.TaskScreen

/** A FragmentActivity so BiometricPrompt can attach to it. */
class MainActivity : FragmentActivity() {
    private var pairing by mutableStateOf<PairingLink?>(null)
    private var openTask by mutableStateOf<Pair<String, Boolean>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { RelayTheme { App() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent?.data?.toString()?.let { PairingLink.parse(it) }?.let { pairing = it }
        intent?.getStringExtra(Notifier.EXTRA_TASK)?.let { openTask = it to (intent.getStringExtra(Notifier.EXTRA_ACTION) == "approve") }
    }

    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    @Composable
    private fun App() {
        val nav = rememberNavController()
        val start = if (Relay.session.paired && pairing == null) "home" else "pair"
        LaunchedEffect(openTask) {
            openTask?.let { (id, approve) -> if (Relay.session.paired) nav.navigate("task/$id?approve=$approve"); openTask = null }
        }
        NavHost(nav, start) {
            composable("pair") {
                PairScreen(pairing) {
                    pairing = null
                    Notifier.schedule(this@MainActivity)
                    askForNotifications()
                    nav.navigate("home") { popUpTo("pair") { inclusive = true } }
                }
            }
            composable("home") {
                HomeScreen(onOpen = { nav.navigate("task/$it?approve=false") }, onSettings = { nav.navigate("settings") }, onMachines = { nav.navigate("machines") })
            }
            composable("task/{id}?approve={approve}", arguments = listOf(
                navArgument("id") { type = NavType.StringType },
                navArgument("approve") { type = NavType.BoolType; defaultValue = false },
            )) { entry ->
                TaskScreen(entry.arguments?.getString("id") ?: "", entry.arguments?.getBoolean("approve") ?: false) { nav.popBackStack() }
            }
            composable("machines") { MachinesScreen(onBack = { nav.popBackStack() }) }
            composable("settings") {
                SettingsScreen(onBack = { nav.popBackStack() }, onMachines = { nav.navigate("machines") }, onSignedOut = {
                    nav.navigate("pair") { popUpTo(0) }
                })
            }
        }
    }
}
