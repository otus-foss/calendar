package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStoreException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * For every saved login: sends the changes that wait, then fetches what changed. One run happens at
 * a time, logins run side by side, and a problem of one leaves the others alone.
 */
internal class JmapCalendarSync(
    private val connections: JmapConnections,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
    private val guard: LoginGuard,
    private val orders: LoginLocks,
    private val sender: ChangeSender,
    /** Where a run happens, since it reads answers and builds maps of thousands of events. */
    private val work: CoroutineContext,
    private val clock: DeviceClock = DeviceClock(),
) : CalendarSync {
    override val status: StateFlow<SyncStatus> = copy.status

    private val running = Mutex()
    private val count = Mutex()
    private var asked = 0L
    private var answered = 0L

    override suspend fun refresh() {
        val mine = count.withLock { ++asked }
        running.withLock {
            // A run that started after this was asked has done it already.
            if (answered >= mine) return
            val covers = count.withLock { asked }
            withContext(work) { run() }
            answered = covers
        }
    }

    private suspend fun run() {
        var outcome = copy.update { it.copy(running = true) }.let { it.problem to it.failed }
        try {
            outcome = syncAll()
        } finally {
            val (problem, failed) = outcome
            withContext(NonCancellable) {
                copy.update { it.copy(running = false, problem = problem, failed = failed) }
            }
        }
    }

    /** The problem to tell, and the logins that have one. */
    private suspend fun syncAll(): Pair<SyncProblem?, Set<String>> {
        val logins =
            try {
                connections.savedLogins()
            } catch (expected: LoginStoreException) {
                return SyncProblem.Accounts to emptySet()
            }
        if (copy.read().loginsUnread) adoptAll(logins)
        val results =
            coroutineScope {
                logins.map { login -> async { login.id to sync(login) } }.awaitAll()
            }
        sendWhatWaitedForAnotherLogin(results.filter { it.second == null }.map { it.first })
        val problem = results.mapNotNull { it.second }.maxByOrNull { it.weight }
        return problem to results.filter { it.second != null }.map { it.first }.toSet()
    }

    /** Takes in the logins the copy was read without, before any of them waits for its server. */
    private suspend fun adoptAll(logins: List<JmapLogin>) {
        logins.forEach { login ->
            guard.sessionWhileSaved(login.id) { session -> session.commit { copy.adopt(login) } }
        }
        copy.update { it.copy(loginsUnread = false) }
    }

    private suspend fun sync(login: JmapLogin): SyncProblem? =
        try {
            guard.sessionWhileSaved(login.id) { session ->
                orders.of(login.id).withLock {
                    session.commit { copy.adopt(login) }
                    val sent = SendRun()
                    sender.drain(session, login.id, sent)
                    // A server can answer reads and still take no changes.
                    read(login, session) ?: sent.problem
                }
            }
        } catch (error: JmapException) {
            error.problem()
        } catch (expected: LoginStoreException) {
            SyncProblem.Accounts
        }

    private suspend fun read(
        login: JmapLogin,
        session: LoginGuard.LoginSession,
    ): SyncProblem? {
        val calendars = connections.calendarsOf(login)
        val problem = LoginReading(login.id, calendars, session, cache, copy, clock).read()
        // An answer may have said that the session changed, so an account came or went.
        val now = connections.calendarsOf(login)
        if (now.accounts == calendars.accounts) return problem
        return LoginReading(login.id, now, session, cache, copy, clock).read()
    }

    private suspend fun sendWhatWaitedForAnotherLogin(reached: List<String>) {
        if (copy.read().waiting.any { it.needs != null }) sender.send(reached.toSet())
    }
}

/** What a failed request means for the user. */
internal fun JmapException.problem(): SyncProblem =
    when (this) {
        is JmapException.Unauthorized, is JmapException.CredentialsUnavailable -> SyncProblem.SignIn

        // A page that is not JMAP comes from a gateway or a captive portal, not from the server.
        is JmapException.Unreachable, is JmapException.NotJmap -> SyncProblem.Offline

        else -> SyncProblem.Server
    }

/** Which problem to tell when logins have different ones: the one the user can do most about. */
internal val SyncProblem.weight: Int
    get() =
        when (this) {
            SyncProblem.Offline -> 0
            SyncProblem.Server -> 1
            SyncProblem.SignIn -> 2
            SyncProblem.Accounts -> SyncProblem.SignIn.weight + 1
        }
