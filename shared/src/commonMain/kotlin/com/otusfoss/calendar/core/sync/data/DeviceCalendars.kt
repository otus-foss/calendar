package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginLifecycleException
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

/**
 * The calendars on this device: the [events] the screens read, the [sync] that keeps them current,
 * and the queue behind both. `app` makes one per process and registers it as a [LoginLifecycle].
 *
 * [stores] gives the sealed store of a name; with `commit`, a write is on disk when it returns. The
 * device's copy is read in [scope] at once, so it shows before the first sync. A login that was just
 * saved syncs there too, so its events show without waiting for the next sync. [wake] is called
 * once a send leaves changes waiting, so the platform can try again in the background.
 */
class DeviceCalendars(
    private val connections: JmapConnections,
    private val cache: CalendarCache,
    stores: (name: String, commit: Boolean) -> StringMapStore,
    private val scope: CoroutineScope,
    io: CoroutineContext = Dispatchers.IO,
    work: CoroutineContext = Dispatchers.Default,
    wake: () -> Unit = {},
    clock: DeviceClock = DeviceClock(),
) : LoginLifecycle {
    internal val copy = DeviceCopy(cache, stores, connections::savedLogins, io, work)
    private val guard = LoginGuard()
    private val orders = LoginLocks()
    private val sender = ChangeSender(connections, cache, copy, guard, orders, wake, work, clock)
    internal val queue = ChangeQueue(copy, sender)

    val events = StoredEvents(copy, queue)
    internal val refusedForms = StoredRefusedForms(copy)
    val sync: CalendarSync = JmapCalendarSync(connections, cache, copy, guard, orders, sender, work, clock)

    /**
     * What a server refused with no caller waiting for the result, such as during a sync. Each is
     * given once, also after the app closed in between.
     */
    val refusals: Flow<List<RefusedChange>> get() = copy.unheard

    init {
        scope.launch { copy.read() }
    }

    /**
     * Sends the changes that wait, such as from a background job once the network is back. True
     * when some still wait for the network or the server; the job then retries, and [wake] is not
     * called.
     */
    suspend fun sendWaiting(): Boolean = queue.sendWaiting()

    /**
     * Whether all the device keeps of its logins was read. While not, an event that is missing may
     * only be unread.
     */
    suspend fun isAllRead(): Boolean = copy.read().allRead

    /**
     * What the device keeps, once everything of [accounts] was read. Null while some of it may be
     * missing, such as during a first sync.
     */
    internal suspend fun wholeCopyOf(accounts: Set<AccountKey>): CopyState? {
        val saved = accounts.all { guard.hasEventState(cache, it) }
        val state = copy.read()
        return state.takeIf { saved && accounts.all { state.logins[it.loginId]?.isRead == true } }
    }

    /**
     * Whether an event of [account] that is not here may only be unread: the device could not read all
     * it keeps of the login, or has yet to read the account in full again.
     */
    internal suspend fun mayBeUnread(account: AccountKey): Boolean {
        val state = copy.read()
        if (account in state.accounts) return wholeCopyOf(setOf(account)) == null
        return state.loginsUnread || state.logins[account.loginId]?.unread == true
    }

    /** Whether a change waits to reach its server, also one still held for Undo. */
    val hasWaiting: Boolean get() =
        copy.state.value.waiting
            .isNotEmpty()

    /**
     * How many changes of [loginId] never reached its server, which removing it would lose: those
     * that wait, and the refused events whose text is still offered again.
     */
    suspend fun waitingCount(loginId: String): Int {
        val state = copy.read()
        return state.waiting.count { it.loginId == loginId } + state.refusedForms.count { it.loginId == loginId }
    }

    /**
     * Runs [block] with the calls for [account], for work that needs its server and so cannot wait
     * in the queue. Removing the login ends it. Null then, and when the login does not reach the account.
     */
    internal suspend fun <T> withAccount(
        account: AccountKey,
        block: suspend (CalendarAccountCalls) -> T,
    ): T? = guard.sessionWhileSaved(account.loginId) { connections.callsFor(account)?.let { block(it) } }

    override suspend fun connected(loginId: String) {
        guard.renew(loginId)
        scope.launch { sync.refresh() }
    }

    /**
     * Ends what runs for the login and erases its cache, which a sync can fill again. What never
     * reached the server stays until [removed], since the removal may still stop.
     */
    override suspend fun removing(loginId: String) {
        try {
            guard.close(loginId) { cache.forget(loginId) }
        } catch (error: CacheStorageException) {
            throw LoginLifecycleException(error)
        }
    }

    override suspend fun removeFailed(loginId: String) = guard.reopen(loginId)

    /** Drops the rest of the login; a change still waiting for it is lost. */
    override suspend fun removed(loginId: String) {
        copy.update { it.withoutLogin(loginId) }
    }
}

/** The accounts whose events the device has yet to read in full, such as during a first sync. */
suspend fun DeviceCalendars.unreadAccounts(): Set<AccountKey> =
    copy
        .read()
        .accounts.keys
        .filterTo(mutableSetOf()) { mayBeUnread(it) }

/** Whether the events of [account] were read in full and show: only then does it have a saved state. */
private suspend fun LoginGuard.hasEventState(
    cache: CalendarCache,
    account: AccountKey,
): Boolean =
    sessionWhileSaved(account.loginId) { session ->
        // A commit saves the state before it shows the events, so this waits for it to end.
        session.commit { cache.readValue(account.loginId, eventStateName(account.accountId)) != null }
    } == true
