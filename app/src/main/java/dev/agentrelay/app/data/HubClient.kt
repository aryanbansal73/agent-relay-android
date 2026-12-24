package dev.agentrelay.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class HubException(val status: Int, message: String) : IOException(message)

/** A thin client for the hub's owner API, authorized by the phone token. */
class HubClient(private val base: String, private val token: String?) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun get(path: String) = call("GET", path, null)
    suspend fun post(path: String, body: JsonElement? = null, headers: Map<String, String> = emptyMap()) =
        call("POST", path, body ?: JsonObject(emptyMap()), headers)

    private suspend fun call(method: String, path: String, body: JsonElement?, headers: Map<String, String> = emptyMap()): JsonElement =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(base + path)
            token?.let { builder.header("Authorization", "Bearer $it") }
            headers.forEach { (k, v) -> builder.header(k, v) }
            builder.method(method, body?.let { json.encodeToString(JsonElement.serializer(), it).toRequestBody(JSON) })
            http.newCall(builder.build()).execute().use { response ->
                val text = response.body.string()
                val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull()
                if (!response.isSuccessful) {
                    val detail = (parsed as? JsonObject)?.str("detail") ?: "HTTP ${response.code}"
                    throw HubException(response.code, detail)
                }
                parsed ?: JsonObject(emptyMap())
            }
        }

    // Typed helpers for the calls the app makes.
    suspend fun feed() = Feed.from(get("/v1/mobile/feed").obj())
    suspend fun plan(id: String) = get("/v1/tasks/$id/plan").obj()
    suspend fun machines(): Fleet {
        val fleet = fleet()
        // Viewers may not see accounts, and older hubs don't have them.
        val plans = try { get("/v1/accounts") } catch (e: HubException) { null }
        return Fleet.from(fleet, plans)
    }
    suspend fun resumePlan(adapter: String) = post("/v1/accounts/$adapter/resume")
    suspend fun pushAddress(url: String?) =
        if (url == null) call("DELETE", "/v1/mobile/push", null) else call("PUT", "/v1/mobile/push", buildJsonObject { put("endpoint", url) })
    suspend fun fleet() = get("/v1/fleet").obj()
    suspend fun decide(id: String, digest: String, decision: String) =
        post("/v1/tasks/$id/decisions", buildJsonObject { put("digest", digest); put("decision", decision) })
    suspend fun stop(id: String, digest: String) = post("/v1/tasks/$id/stop", buildJsonObject { put("digest", digest) })
    suspend fun steer(id: String, message: String) = post("/v1/tasks/$id/steer", buildJsonObject { put("message", message) })
    suspend fun pause(paused: Boolean) = post("/v1/control/pause", buildJsonObject { put("paused", paused) })
    suspend fun approvalRequest(id: String) = post("/v1/tasks/$id/approval-requests").obj()
    suspend fun classify(draft: JsonObject) = post("/v1/routing/classify", draft).obj()
    suspend fun create(task: JsonObject) =
        post("/v1/tasks", task, mapOf("Idempotency-Key" to "phone-" + UUID.randomUUID().toString().replace("-", ""))).obj()

    companion object {
        private val JSON = "application/json".toMediaType()
        private val http = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

        suspend fun redeem(link: PairingLink, name: String): String {
            val body = buildJsonObject { put("code", link.code); put("name", name) }
            return HubClient(link.hub, null).post("/v1/phones/redeem", body).obj().str("token")
                ?: throw HubException(500, "The hub did not return a token")
        }
    }
}
