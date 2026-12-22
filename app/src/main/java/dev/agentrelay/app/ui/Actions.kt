package dev.agentrelay.app.ui

import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.str
import kotlinx.coroutines.launch

/**
 * Approve one task. Standard tasks: a fingerprint check, then the decision. Restricted tasks need the owner's
 * passkey, which lives in the browser, so the hub's approval page opens in a Custom Tab.
 */
fun approve(activity: FragmentActivity, id: String, digest: String, objective: String, needsPasskey: Boolean, done: (String) -> Unit) {
    if (needsPasskey) {
        activity.lifecycleScope.launch {
            runCatching { Relay.client().approvalRequest(id) }.fold(
                { openInTab(activity, "${Relay.session.hub}/dashboard/approve/${it.str("request_id")}") },
                { done(Relay.friendly(it)) })
        }
        return
    }
    confirmWithDevice(activity, "Approve this task?", objective.take(80)) {
        activity.lifecycleScope.launch {
            done(runCatching { Relay.client().decide(id, digest, "approve") }.fold({ "Approved" }, { Relay.friendly(it) }))
            Relay.refresh()
        }
    }
}

fun reject(activity: FragmentActivity, id: String, digest: String, done: (String) -> Unit) {
    activity.lifecycleScope.launch {
        done(runCatching { Relay.client().decide(id, digest, "reject") }.fold({ "Rejected" }, { Relay.friendly(it) }))
        Relay.refresh()
    }
}

fun openInTab(context: Context, url: String) {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url.toUri())
}

