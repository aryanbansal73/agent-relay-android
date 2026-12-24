package dev.agentrelay.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

// The hub's JSON is read leniently: a missing field never crashes the app.
fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())
fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content
fun JsonObject.num(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

data class FeedItem(
    val id: String, val objective: String, val project: String, val status: String, val digest: String,
    val needsPasskey: Boolean, val kind: String?, val effort: String?, val agent: String?, val machine: String?,
    val line: String, val updated: String?,
) {
    companion object {
        fun from(o: JsonObject) = FeedItem(
            id = o.str("task_id") ?: "", objective = o.str("objective") ?: "(no objective)", project = o.str("project") ?: "",
            status = o.str("status") ?: "", digest = o.str("digest") ?: "", needsPasskey = o.bool("needs_passkey"),
            kind = o.str("kind"), effort = o.str("effort"), agent = o.str("agent"), machine = o.str("machine"),
            line = o.str("line") ?: "", updated = o.str("updated"),
        )
    }
}

data class Feed(
    val needsYou: List<FeedItem>, val active: List<FeedItem>, val recent: List<FeedItem>,
    val paused: Boolean, val machinesLive: Int, val signedOut: List<String> = emptyList(),
) {
    companion object {
        fun from(o: JsonObject) = Feed(
            needsYou = o["needs_you"].arr().map { FeedItem.from(it.obj()) },
            active = o["active"].arr().map { FeedItem.from(it.obj()) },
            recent = o["recent"].arr().map { FeedItem.from(it.obj()) },
            paused = o.bool("paused"), machinesLive = o.int("machines_live") ?: 0,
            signedOut = o["signed_out"].arr().map { it.obj() }.map { "${agentLabel(it.str("adapter") ?: "")} on ${it.str("worker_id")}" },
        )
    }
}

/** Plain words for the hub's statuses: the phone never shows raw state names. */
fun statusLabel(status: String) = when (status) {
    "awaiting_approval" -> "Needs approval"
    "review" -> "Ready to review"
    "queued" -> "Queued"
    "running" -> "Working"
    "uncertain" -> "Checking"
    "pipeline" -> "In a pipeline"
    "complete" -> "Done"
    "failed" -> "Failed"
    "cancelled" -> "Stopped"
    "rejected" -> "Rejected"
    else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Access presets, the same as the dashboard's (after t3code's permission modes). */
enum class Access(val label: String, val actions: List<String>) {
    READ("Read only", listOf("read_inputs", "review_patch")),
    EDIT("Edit and test", listOf("read_inputs", "edit_sandbox", "run_scoped_tests", "return_patch")),
    FULL("Full", listOf("read_inputs", "edit_sandbox", "run_scoped_tests", "return_patch", "review_patch", "propose_handoff")),
}
