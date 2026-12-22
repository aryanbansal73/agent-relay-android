package dev.agentrelay.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.agentrelay.app.MainActivity
import dev.agentrelay.app.R
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.FeedItem
import dev.agentrelay.app.data.statusLabel
import java.util.concurrent.TimeUnit

object Notifier {
    const val APPROVALS = "approvals"
    const val RESULTS = "results"
    const val EXTRA_TASK = "task_id"
    const val EXTRA_ACTION = "action"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(APPROVALS, "Needs your approval", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "A task is waiting for you to approve it" })
        manager.createNotificationChannel(NotificationChannel(RESULTS, "Finished tasks", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "A task is ready to review or has failed" })
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<FeedWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("feed", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("feed")
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun open(context: Context, item: FeedItem, action: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TASK, item.id).putExtra(EXTRA_ACTION, action)
        return PendingIntent.getActivity(context, (item.id + action).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Post notifications for items not seen before. Approve opens the app for a fingerprint check; Reject works in place. */
    fun announce(context: Context, needsYou: List<FeedItem>, finished: List<FeedItem>) {
        if (!Relay.session.notifications) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val seen = Relay.session.seen
        val manager = NotificationManagerCompat.from(context)
        for (item in needsYou.filter { "${it.id}:${it.status}" !in seen }) {
            val detail = listOfNotNull(item.agent, item.effort?.let { "$it effort" }).joinToString(" · ")
            val builder = NotificationCompat.Builder(context, if (item.status == "review") RESULTS else APPROVALS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(statusLabel(item.status))
                .setContentText(item.objective)
                .setStyle(NotificationCompat.BigTextStyle().bigText(if (detail.isEmpty()) item.objective else "${item.objective}\n$detail"))
                .setContentIntent(open(context, item, null))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
            if (item.status == "awaiting_approval") {
                builder.addAction(0, "Approve", open(context, item, "approve"))
                if (!item.needsPasskey) builder.addAction(0, "Reject", ActionReceiver.reject(context, item))
            }
            manager.notify(item.id.hashCode(), builder.build())
        }
        for (item in finished.filter { "${it.id}:${it.status}" !in seen }) {
            manager.notify(item.id.hashCode(), NotificationCompat.Builder(context, RESULTS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(statusLabel(item.status))
                .setContentText(item.objective)
                .setContentIntent(open(context, item, null))
                .setAutoCancel(true).build())
        }
        Relay.session.seen = (needsYou + finished).map { "${it.id}:${it.status}" }.toSet() + seen.toList().takeLast(200)
    }
}

/** Checks the hub every 15 minutes while the app is closed. */
class FeedWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Relay.session.paired) return Result.success()
        val feed = Relay.refresh() ?: return Result.retry()
        Notifier.announce(applicationContext, feed.needsYou, feed.recent.filter { it.status == "failed" }.take(5))
        return Result.success()
    }
}
