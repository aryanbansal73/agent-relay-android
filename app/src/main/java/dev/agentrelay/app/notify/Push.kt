package dev.agentrelay.app.notify

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.agentrelay.app.Relay
import dev.agentrelay.app.data.HubException
import java.util.concurrent.TimeUnit
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * Instant alerts through UnifiedPush. A push app on the phone, such as ntfy, holds the connection.
 * A push only means "look now": the app ignores what it says and asks the hub over its own sign-in,
 * so someone who learns the address can make the phone check, and nothing else.
 */
object Push {
    fun available(context: Context) = UnifiedPush.getDistributors(context).isNotEmpty()

    /** Turn instant alerts on. [done] gets false when no push app was chosen. */
    fun enable(activity: Activity, done: (Boolean) -> Unit) = UnifiedPush.tryUseCurrentOrDefaultDistributor(activity) { chosen ->
        if (chosen) {
            Relay.session.push = true
            UnifiedPush.register(activity, messageForDistributor = "Agent Relay alerts")
        }
        done(chosen)
    }

    /** The push app may have changed the address while this app was closed. */
    fun renew(context: Context) {
        if (Relay.session.paired && Relay.session.push) UnifiedPush.register(context, messageForDistributor = "Agent Relay alerts")
    }

    fun disable(context: Context) {
        Relay.session.push = false
        Relay.session.pushEndpoint = null
        UnifiedPush.unregister(context)
        tellHub(context)
    }

    /** Give the hub the current address, or none, trying again until it is reachable. */
    fun tellHub(context: Context) = WorkManager.getInstance(context).enqueueUniqueWork("push-address", ExistingWorkPolicy.REPLACE,
        OneTimeWorkRequestBuilder<PushAddressWorker>().setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())

    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<FeedWorker>().setConstraints(online)
        // Before Android 12 an expedited job needs a visible notification of its own.
        if (Build.VERSION.SDK_INT >= 31) request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        WorkManager.getInstance(context).enqueueUniqueWork("feed-now", ExistingWorkPolicy.APPEND_OR_REPLACE, request.build())
    }

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}

class RelayPushService : PushService() {
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        if (!Relay.session.push) return
        Relay.session.pushEndpoint = endpoint.url
        Push.tellHub(applicationContext)
    }

    override fun onMessage(message: PushMessage, instance: String) {
        if (Relay.session.paired && Relay.session.push) Push.checkNow(applicationContext)
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) = lost()

    override fun onUnregistered(instance: String) = lost()

    /** The 15-minute check keeps working. The Settings screen shows that alerts are not instant now. */
    private fun lost() {
        Relay.session.pushEndpoint = null
        if (Relay.session.paired) Push.tellHub(applicationContext)
    }
}

class PushAddressWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Relay.session.paired) return Result.success()
        return try {
            Relay.client().pushAddress(Relay.session.pushEndpoint)
            Relay.session.pushProblem = null
            Result.success()
        } catch (e: HubException) {
            // The hub refuses addresses on private networks, for example. Trying again won't help.
            Relay.session.pushProblem = e.message
            if (e.status >= 500) Result.retry() else Result.failure()
        } catch (e: java.io.IOException) {
            Result.retry()
        }
    }
}
