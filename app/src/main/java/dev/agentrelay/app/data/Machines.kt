package dev.agentrelay.app.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One agent on one machine, and whether that machine is signed in to use it. */
data class MachineAgent(val name: String, val account: String, val state: String, val onPlan: Boolean) {
    val label get() = agentLabel(name)
    val signedOut get() = state == "auth_failed"
    /** Plain words, and what to do about it. */
    val status get() = when (state) {
        "ready" -> if (onPlan) "Signed in" else "Ready"
        "auth_failed" -> "Signed out"
        "rate_limited" -> "At its limit"
        else -> state.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

data class Machine(val name: String, val live: Boolean, val os: String?, val busy: Int, val slots: Int, val agents: List<MachineAgent>)

/** A Claude or ChatGPT plan. Every machine signed in to it shares its limits. */
data class Plan(
    val adapter: String, val account: String, val state: String, val machines: List<String>,
    val running: Int, val runs: Int, val mine: Boolean,
)

data class Fleet(val machines: List<Machine>, val plans: List<Plan>) {
    companion object {
        fun from(fleet: JsonObject, accounts: JsonElement?) = Fleet(
            machines = fleet["workers"].arr().map { it.obj() }.filter { !it.bool("builtin") }.map { w ->
                val slots = w["slots"].obj()
                Machine(
                    w.str("worker_id") ?: "", w.bool("live"), w.str("os"), slots.int("busy") ?: 0, slots.int("total") ?: 0,
                    w["adapters"].arr().map { it.obj() }.map { a ->
                        MachineAgent(a.str("adapter") ?: "", a.str("account_alias") ?: "", a.str("state") ?: "",
                            a.str("login") == "subscription")
                    },
                )
            },
            plans = accounts.arr().map { it.obj() }.map { p ->
                Plan(p.str("adapter") ?: "", p.str("account_alias") ?: "", p.str("state") ?: "",
                    p["machines"].arr().mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content },
                    p.int("running") ?: 0, p.int("runs_5h") ?: 0, p.bool("mine"))
            },
        )
    }
}

fun agentLabel(adapter: String) = when (adapter) {
    "claude-code" -> "Claude Code"
    "codex" -> "Codex"
    else -> adapter
}

fun planState(state: String) = when (state) {
    "ok" -> "Healthy"
    "slowed" -> "Slowed down: one task at a time for a day"
    "limited" -> "At its limit: waits for the reset"
    "stopped" -> "Stopped: the provider suspended an account"
    else -> state
}
