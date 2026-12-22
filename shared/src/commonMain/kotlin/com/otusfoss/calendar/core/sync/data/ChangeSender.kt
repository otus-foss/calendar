package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.LoginStoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** What one pass over the queue has tried. */
internal class SendRun {
    /** Changes that failed without a clear answer, which this run does not try again. */
    val passed = mutableSetOf<String>()

    /** Logins this run is done with: their server does not answer or wants the user. */
    val stopped = mutableSetOf<String>()

    /** How many changes the server took. */
    var taken = 0

    /** Whether something waits that a later try may deliver. */
    var retry = false
}

/**
 * Delivers the waiting changes, in order for each object and with one sender per login at a time.
 * A server out of reach keeps everything; a refused change is dropped with those that need it.
 */
internal class ChangeSender(
    private val connections: JmapConnections,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
    private val guard: LoginGuard,
    private val orders: LoginLocks,
    /** Asks for a later run, once something is left that waits for the network or the server. */
    private val wake: () -> Unit,
    private val work: CoroutineContext,
) {
    private val triesLock = Mutex()
    private val tries = QueueTries()

    /** Sends what waits of [logins], or of every login, until nothing more can go. */
    suspend fun send(logins: Set<String>? = null): SendRun =
        withContext(work) {
            val run = SendRun()
            do {
                val before = run.taken
                val waiting = copy.read().waiting.map { it.loginId }
                waiting.distinct().filter { logins == null || it in logins }.forEach { send(it, run) }
                // A change may have waited for one of another login.
            } while (run.taken > before)
            run
        }

    private suspend fun send(
        loginId: String,
        run: SendRun,
    ) {
        try {
            guard.session(loginId) { session ->
                orders.of(loginId).withLock { drain(session, loginId, run) }
            }
        } catch (expected: CancellationException) {
            // The login was removed meanwhile; only the caller's own cancellation goes on.
            currentCoroutineContext().ensureActive()
        }
    }

    /** Sends what waits of [loginId]; the caller holds its order lock. */
    suspend fun drain(
        session: LoginGuard.LoginSession,
        loginId: String,
        run: SendRun,
    ) {
        var unclear = 0
        while (loginId !in run.stopped) {
            val change = copy.read().waiting.nextFor(loginId, run.passed) ?: break
            when (val delivery = attempt(change)) {
                is Delivery.Answered -> {
                    record(session, change, delivery)
                    if (delivery.accepted) run.taken++
                    unclear = 0
                }

                Delivery.Later -> {
                    run.stop(loginId, retry = true)
                }

                Delivery.Blocked -> {
                    run.stop(loginId, retry = false)
                }

                Delivery.Unclear -> {
                    passOver(session, change, run)
                    unclear++
                    if (unclear >= QUEUE_MAX_UNCLEAR) run.stop(loginId, retry = true)
                }
            }
        }
        if (run.retry) wake()
    }

    private suspend fun attempt(change: WaitingChange): Delivery =
        try {
            val account = accountCalls(change)
            when {
                account == null -> refused()
                change.kind == ObjectKind.Event -> account.deliverEvent(change, copy)
                else -> account.deliverCalendar(change, copy)
            }
        } catch (error: JmapException) {
            error.delivery()
        } catch (expected: LoginStoreException) {
            Delivery.Blocked
        }

    /** The change's account; null when the login is gone or no longer reaches it. */
    private suspend fun accountCalls(change: WaitingChange): CalendarAccountCalls? {
        val login = connections.savedLogins().firstOrNull { it.id == change.loginId } ?: return null
        val calendars = connections.calendarsOf(login)
        return calendars.takeIf { there -> there.accounts.any { it.id == change.accountId } }?.account(change.accountId)
    }

    private suspend fun record(
        session: LoginGuard.LoginSession,
        change: WaitingChange,
        answer: Delivery.Answered,
    ) = session.commit {
        cache.save(change.loginId, answer.cache)
        val done = setOf(change.id)
        copy.update { state ->
            val now = answer.copy(state)
            if (answer.accepted) now.without(done) else now.refusing(done)
        }
    }

    /** Leaves [change] for a later run, and drops it once it failed too often on a working server. */
    private suspend fun passOver(
        session: LoginGuard.LoginSession,
        change: WaitingChange,
        run: SendRun,
    ) {
        run.passed += change.id
        // A failure counts only while the server takes other requests.
        val counts = run.taken > 0 || takesRequests(change)
        if (counts && triesLock.withLock { tries.reachedLimit(change.id) }) {
            record(session, change, Delivery.Answered(accepted = false))
        } else {
            run.retry = true
        }
    }

    private suspend fun takesRequests(change: WaitingChange): Boolean =
        try {
            accountCalls(change)?.setEvents() != null
        } catch (expected: JmapException) {
            false
        } catch (expected: LoginStoreException) {
            false
        }

    private fun SendRun.stop(
        loginId: String,
        retry: Boolean,
    ) {
        stopped += loginId
        if (retry) this.retry = true
    }
}
