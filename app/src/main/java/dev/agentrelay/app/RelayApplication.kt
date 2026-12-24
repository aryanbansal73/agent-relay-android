package dev.agentrelay.app

import android.app.Application
import dev.agentrelay.app.data.Feed
import dev.agentrelay.app.data.HubClient
import dev.agentrelay.app.data.HubException
import dev.agentrelay.app.data.Session
import dev.agentrelay.app.notify.Notifier
import dev.agentrelay.app.notify.Push
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class RelayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Relay.init(this)
        Notifier.createChannels(this)
        if (Relay.session.paired) { Notifier.schedule(this); Push.renew(this) }
    }
}

/** App-wide state: the paired session, a client for it, and the last feed. */
object Relay {
    lateinit var session: Session
        private set
    private val _feed = MutableStateFlow<Feed?>(null)
    val feed: StateFlow<Feed?> = _feed
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun init(app: Application) {
        session = Session(app)
    }

    fun client(): HubClient = HubClient(session.hub ?: "", session.token)

    suspend fun refresh(): Feed? = try {
        client().feed().also { _feed.value = it; _error.value = null }
    } catch (e: Exception) {
        _error.value = friendly(e)
        null
    }

    /** Show a feed without asking the hub (screenshot tests). */
    fun show(feed: Feed) { _feed.value = feed }

    fun signOut() {
        session.clear()
        _feed.value = null
    }

    fun friendly(e: Throwable): String = when {
        e is HubException && e.status == 403 && e.message?.contains("paired") == true ->
            "This phone was signed out. Pair it again from the dashboard."
        e is HubException -> e.message ?: "The hub refused that"
        e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException ->
            "Can't reach your hub. Is Tailscale on, or are you on the same network?"
        else -> e.message ?: "Something went wrong"
    }
}
