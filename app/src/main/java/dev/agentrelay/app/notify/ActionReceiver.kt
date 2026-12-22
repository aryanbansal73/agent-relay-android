package dev.agentrelay.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.FeedItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reject straight from the notification. Rejecting is safe without a fingerprint: it never runs anything. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("task_id") ?: return
        val digest = intent.getStringExtra("digest") ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val message = runCatching { Relay.client().decide(id, digest, "reject") }
                .fold({ "Rejected" }, { Relay.friendly(it) })
            withContext(Dispatchers.Main) {
                NotificationManagerCompat.from(context).cancel(id.hashCode())
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
            pending.finish()
        }
    }

    companion object {
        fun reject(context: Context, item: FeedItem): PendingIntent = PendingIntent.getBroadcast(
            context, ("reject" + item.id).hashCode(),
            Intent(context, ActionReceiver::class.java).putExtra("task_id", item.id).putExtra("digest", item.digest),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
