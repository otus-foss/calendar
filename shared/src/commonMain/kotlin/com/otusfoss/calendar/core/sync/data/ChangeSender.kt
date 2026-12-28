package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.LoginStoreException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** What one pass over the queue has tried. Unless [asksAgain] is off, what it leaves asks for a later one. */
internal class SendRun(
    val asksAgain: Boolean = true,
) {
    /** Changes that failed without a clear answer, which this run does not try again. */
    val passed = mutableSetOf<String>()

    /** Logins this run is done with: their server does not answer or wants the user. */
    val stopped = mutableSetOf<String>()

    /** How many changes the servers took, which tells whether another round can bring more. */
    var taken = 0

    /** Whether something waits that a later try may deliver. */
    var retry = false

    /** What kept a change from going out, which a sync tells the user. */
    var problem: SyncProblem? = null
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
    private val clock: DeviceClock = DeviceClock(),
) {
    private val triesLock = Mutex()
    private val tries = QueueTries()

    /** Sends what waits of [logins], or of every login, until nothing more can go. */
    suspend fun send(
        logins: Set<String>? = null,
        run: SendRun = SendRun(),
    ): SendRun =
        withContext(work) {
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
        guard.sessionWhileSaved(loginId) { session ->
            orders.of(loginId).withLock { drain(session, loginId, run) }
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
            when (val delivery = attempt(session, change)) {
                is Delivery.Answered -> {
                    record(session, change, delivery, run)
                    unclear = 0
                }

                is Delivery.Later -> {
                    run.problem = delivery.problem
                    run.stop(loginId, retry = true)
                }

                is Delivery.Blocked -> {
                    run.problem = delivery.problem
                    run.stop(loginId, retry = false)
                }

                Delivery.Unread -> {
                    run.passed += change.id
                    run.retry = true
                }

                Delivery.Unclear -> {
                    passOver(session, change, run)
                    unclear++
                    if (unclear >= QUEUE_MAX_UNCLEAR) run.stop(loginId, retry = true)
                }
            }
        }
        if (run.retry && run.asksAgain) wake()
    }

    private suspend fun attempt(
        session: LoginGuard.LoginSession,
        change: WaitingChange,
    ): Delivery =
        try {
            val account = connections.callsFor(change.account)
            // The organizer may have called the meeting off since the last sync.
            if (change.answersMail && account != null) {
                MailReading(change.account, account, session, copy, clock).readNew()
            }
            when {
                account == null -> outOfReach(change)
                change.kind == ObjectKind.Event -> account.deliverEvent(change, copy, connections::callsFor)
                else -> account.deliverCalendar(change, copy)
            }
        } catch (error: JmapException) {
            error.delivery()
        } catch (expected: LoginStoreException) {
            Delivery.Blocked(SyncProblem.SignIn)
        }

    private suspend fun record(
        session: LoginGuard.LoginSession,
        change: WaitingChange,
        answer: Delivery.Answered,
        run: SendRun,
    ) = session.commit {
        if (answer.accepted) run.taken++
        val before = copy.read()
        cache.save(change.loginId) { answer.cache(this, before) }
        val done = setOf(change.id)
        copy.update { state ->
            val now = answer.copy(state)
            if (answer.accepted) now.without(done) else now.refusing(done)
        }
    }

    /** Leaves [change] for a later run. Once it failed too often on a working server, it is dropped. */
    private suspend fun passOver(
        session: LoginGuard.LoginSession,
        change: WaitingChange,
        run: SendRun,
    ) {
        run.passed += change.id
        // A failure counts only while the server it went to takes other requests.
        val last =
            takesRequests(change) &&
                triesLock.withLock {
                    tries.keep(copy.read().waiting.mapTo(HashSet()) { it.id })
                    tries.reachedLimit(change.id)
                }
        val outcome = if (last) outcomeOf(change) else Delivery.Later()
        if (outcome is Delivery.Answered) {
            record(session, change, outcome, run)
        } else {
            run.problem = SyncProblem.Server
            run.retry = true
        }
    }

    /** What the tries of [change] led to: refused unless the server took one of them after all. */
    private suspend fun outcomeOf(change: WaitingChange): Delivery =
        try {
            // It may have gone out for the first time just now.
            val tried = copy.read().waiting.firstOrNull { it.id == change.id }
            tried?.let { connections.callsFor(it.account)?.outcomeOfTried(it) } ?: refused()
        } catch (expected: JmapException) {
            Delivery.Later()
        } catch (expected: LoginStoreException) {
            Delivery.Later()
        }

    private suspend fun CalendarAccountCalls.outcomeOfTried(change: WaitingChange): Delivery? =
        if (change.kind == ObjectKind.Event) outcomeOf(change, copy) else calendarOutcomeOf(change)

    private suspend fun takesRequests(change: WaitingChange): Boolean =
        try {
            connections.callsFor(change.account)?.setEvents() != null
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
