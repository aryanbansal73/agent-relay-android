package dev.agentrelay.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.fragment.app.FragmentActivity
import com.github.takahirom.roborazzi.captureRoboImage
import dev.agentrelay.app.data.Feed
import dev.agentrelay.app.data.FeedItem
import dev.agentrelay.app.data.Fleet
import dev.agentrelay.app.data.obj
import dev.agentrelay.app.ui.HomeScreen
import dev.agentrelay.app.ui.MachinesScreen
import dev.agentrelay.app.ui.SettingsScreen
import dev.agentrelay.app.ui.PairScreen
import dev.agentrelay.app.ui.RelayTheme
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the main screens to PNGs (build/outputs/roborazzi) so the layout can be checked without a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<FragmentActivity>()

    private fun item(id: String, objective: String, status: String, kind: String, effort: String, agent: String?, line: String = "", passkey: Boolean = false) =
        FeedItem(id, objective, "parser-demo", status, "sha256:$id", passkey, kind, effort, agent, agent?.let { "laptop" }, line, null)

    @Test fun pair() {
        compose.setContent { RelayTheme { PairScreen(null) {} } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/pair.png")
    }

    @Test fun home() {
        Relay.show(Feed(
            needsYou = listOf(
                item("a1", "Fix the off-by-one in the tokenizer so the last field is not dropped", "awaiting_approval", "bugfix", "low", "claude-code"),
                item("a2", "Review the auth module patch before merge", "awaiting_approval", "review", "medium", "codex", passkey = true),
            ),
            active = listOf(item("b1", "Update the README with the new setup steps", "running", "docs", "low", "claude-code", "Editing README.md")),
            recent = listOf(item("c1", "Investigate the stale cache under concurrent writes", "review", "investigate", "high", "codex"),
                item("c2", "Add tests for the parser edge cases", "failed", "tests", "medium", "claude-code")),
            paused = false, machinesLive = 2, signedOut = listOf("Codex on laptop-b"),
        ))
        compose.setContent { RelayTheme { HomeScreen(onOpen = {}, onSettings = {}, live = false) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/home.png")
    }

    @Test fun machines() {
        compose.setContent { RelayTheme { MachinesScreen(onBack = {}, initial = sampleFleet()) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/machines.png")
    }

    @Test fun settings() {
        Relay.session.push = true
        compose.setContent { RelayTheme { SettingsScreen(onBack = {}, onMachines = {}, onSignedOut = {}) } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings.png")
    }
}

fun sampleFleet() = Fleet.from(Json.parseToJsonElement("""{"workers": [
    {"worker_id": "local-mock", "builtin": true, "live": true, "adapters": []},
    {"worker_id": "desktop-a", "live": true, "os": "macos", "slots": {"total": 1, "busy": 1}, "adapters": [
        {"adapter": "claude-code", "account_alias": "claude-plan", "state": "ready", "login": "subscription"}]},
    {"worker_id": "laptop-b", "live": true, "os": "linux", "slots": {"total": 1, "busy": 0}, "adapters": [
        {"adapter": "codex", "account_alias": "chatgpt-plan", "state": "auth_failed", "login": "subscription"}]}]}""").obj(),
    Json.parseToJsonElement("""[
    {"adapter": "claude-code", "account_alias": "claude-plan", "state": "slowed", "machines": ["desktop-a"], "running": 1, "runs_5h": 4, "mine": true},
    {"adapter": "codex", "account_alias": "chatgpt-plan", "state": "ok", "machines": ["laptop-b"], "running": 0, "runs_5h": 1, "mine": true}]"""))
