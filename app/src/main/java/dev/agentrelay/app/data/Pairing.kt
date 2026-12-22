package dev.agentrelay.app.data

import java.net.URI
import java.net.URLDecoder

/** What the dashboard's QR code holds: relay://pair?hub=<url>&code=<one-time code>. */
data class PairingLink(val hub: String, val code: String) {
    companion object {
        fun parse(text: String): PairingLink? {
            val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
            if (uri.scheme != "relay" || uri.host != "pair") return null
            val params = (uri.rawQuery ?: return null).split("&").mapNotNull {
                val i = it.indexOf('=')
                if (i <= 0) null else it.substring(0, i) to URLDecoder.decode(it.substring(i + 1), "UTF-8")
            }.toMap()
            val hub = params["hub"]?.trimEnd('/') ?: return null
            val code = params["code"] ?: return null
            if (!(hub.startsWith("http://") || hub.startsWith("https://")) || code.length !in 8..64) return null
            return PairingLink(hub, code)
        }
    }
}

/** True when traffic to this hub is not protected by TLS or a tailnet. */
fun isUnprotected(hub: String): Boolean {
    if (hub.startsWith("https://")) return false
    val host = runCatching { URI(hub).host }.getOrNull() ?: return true
    if (host.endsWith(".ts.net")) return false
    val parts = host.split(".").mapNotNull { it.toIntOrNull() }
    // 100.64.0.0/10 is the Tailscale address range.
    return !(parts.size == 4 && parts[0] == 100 && parts[1] in 64..127)
}
