package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.storage.DeviceStore
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

/**
 * The one [CopyState] of the process. Every change to it goes through [update], which reads the
 * device's copy first, saves what waits for the server, and only then shows the new state.
 */
internal class DeviceCopy(
    private val cache: CalendarCache,
    stores: (name: String, commit: Boolean) -> StringMapStore,
    private val savedLogins: suspend () -> List<JmapLogin>,
    private val io: CoroutineContext,
    private val work: CoroutineContext,
) {
    private val waitingStore =
        DeviceStore(stores(WaitingChangeStore.name, WaitingChangeStore.commit), WaitingChangeStore)
    private val nameStore = DeviceStore(stores(EventNameStore.name, EventNameStore.commit), EventNameStore)
    private val unheardStore = DeviceStore(stores(UnheardStore.name, UnheardStore.commit), UnheardStore)
    private val formStore = DeviceStore(stores(RefusedFormStore.name, RefusedFormStore.commit), RefusedFormStore)
    private val mailStore =
        DeviceStore(stores(MailInvitationStore.name, MailInvitationStore.commit), MailInvitationStore)
    private val lock = Mutex()

    /** The last state whose names, refusals, and waiting changes all reached the device's stores. */
    private var stored = CopyState()

    /** The mailed invitations the device has stored. They come again, so a change never waits for them. */
    private var storedMail = emptyMap<AccountKey, MailInvitations>()
    private val mutableState = MutableStateFlow(CopyState())
    private val mutableEvents = MutableStateFlow<Map<EventKey, CalendarEvent>?>(null)
    private val mutableInvitations = MutableStateFlow<Map<EventKey, CalendarEvent>>(emptyMap())
    private val mutableCalendars = MutableStateFlow<Map<CalendarKey, JsonObject>?>(null)
    private val mutableStatus = MutableStateFlow(SyncStatus())

    val state: StateFlow<CopyState> = mutableState.asStateFlow()
    val events: StateFlow<Map<EventKey, CalendarEvent>?> = mutableEvents.asStateFlow()

    /** The [mailedInvitations], which are not among [events]. */
    val invitations: StateFlow<Map<EventKey, CalendarEvent>> = mutableInvitations.asStateFlow()
    val calendars: StateFlow<Map<CalendarKey, JsonObject>?> = mutableCalendars.asStateFlow()
    val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

    /** Refusals nobody was told, taken off the list once the collector has had them. */
    val unheard: Flow<List<RefusedChange>> =
        flow {
            state.map { it.unheard }.distinctUntilChanged().filter { it.isNotEmpty() }.collect { news ->
                emit(news.values.toList())
                update { it.copy(unheard = it.unheard - news.keys) }
            }
        }

    /** The state, once the device's copy has been read. */
    suspend fun read(): CopyState = update { it }

    /**
     * Applies [change] and returns the new state. When the device could not store it, as with a full
     * disk, it shows all the same and is stored with a later one, unless [unstored] gives what to show
     * instead.
     */
    suspend fun update(
        unstored: ((CopyState) -> CopyState)? = null,
        change: (CopyState) -> CopyState,
    ): CopyState =
        lock.withLock {
            if (!mutableState.value.read) publish(withContext(work) { load() })
            val before = mutableState.value
            val next = withContext(work) { change(before) }
            withContext(NonCancellable) {
                if (unstored == null || store(next)) publish(next) else publish(unstored(before))
            }
        }

    /** Reads [login]'s kept copy unless the state has it whole, and takes its name from it. */
    suspend fun adopt(login: JmapLogin) {
        val before = read().logins[login.id]
        val kept = if (before == null || before.unread) cache.kept(login.id, work) else null
        update { state ->
            val known = state.logins[login.id]
            when {
                kept != null -> state.withKept(login, kept)
                known != null -> state.copy(logins = state.logins + (login.id to known.copy(name = login.name)))
                else -> state.copy(logins = state.logins + (login.id to StoredLogin(login.name)))
            }
        }
    }

    private suspend fun load(): CopyState {
        val saved =
            try {
                savedLogins()
            } catch (expected: LoginStoreException) {
                null
            }
        val waiting = withContext(io) { waitingStore.read() }.values.flatten().sortedBy { it.position }
        val names = withContext(io) { nameStore.read() }.byAccount()
        val mail = withContext(io) { mailStore.read() }.byAccount()
        val unheard = withContext(io) { unheardStore.read() }
        val forms = withContext(io) { formStore.read() }.values.toList()
        // This is the app's next start, so what was held goes out with the next sync.
        val released = waiting.map { it.copy(held = false) }
        val empty = CopyState(read = true, loginsUnread = saved == null)
        var state =
            empty.copy(names = names, mail = mail, waiting = released, unheard = unheard, refusedForms = forms)
        saved.orEmpty().forEach { state = state.withKept(it, cache.kept(it.id, work)) }
        return saved?.let { dropRemoved(state, it) } ?: state
    }

    /**
     * Without what waits for a login a removal left behind when it ended early. The removal erased its
     * cache first, which tells it apart from a list of logins that no longer reads.
     */
    private suspend fun dropRemoved(
        state: CopyState,
        saved: List<JmapLogin>,
    ): CopyState {
        val listed = saved.mapTo(HashSet()) { it.id }
        val left = (state.waiting.map { it.loginId } + state.refusedForms.map { it.loginId }).toSet() - listed
        val removed =
            left.filter { loginId ->
                val kept = cache.kept(loginId, work)
                !kept.unread && kept.accounts.isEmpty()
            }
        if (removed.isEmpty()) return state
        // As the device has it, so that what is dropped is written.
        stored = state
        storedMail = state.mail
        return removed.fold(state) { left, loginId -> left.withoutLogin(loginId) }
    }

    /** Saving and showing happen together, even when the caller leaves in between. */
    private suspend fun publish(next: CopyState): CopyState =
        withContext(NonCancellable) {
            val before = mutableState.value
            store(next)
            val first = !before.read
            val eventsChanged = before.events !== next.events || before.waiting != next.waiting
            if (first || eventsChanged || before.readableCalendars() != next.readableCalendars()) {
                mutableEvents.value = withContext(work) { next.visibleEvents() }
            }
            if (first || before.calendars !== next.calendars || before.waiting != next.waiting) {
                mutableCalendars.value = next.shownCalendars()
            }
            if (first || eventsChanged || before.mayAskOther(next)) {
                mutableInvitations.value = withContext(work) { next.mailedInvitations() }
            }
            mutableStatus.value = next.status
            mutableState.value = next
            next
        }

    /** Whether the stores have what [next] keeps for a restart. The first one that fails ends it. */
    private suspend fun store(next: CopyState): Boolean =
        withContext(io) {
            val all =
                // Names first: a create still in the queue beside its name is simply named again.
                nameStore.follow(stored.names, next.names) { it.byLogin() } &&
                    // Before the queue, so a refused change is never gone without a word about it.
                    unheardStore.follow(stored.unheard, next.unheard) { it } &&
                    formStore.follow(stored.refusedForms, next.refusedForms) { all -> all.associateBy { it.id } } &&
                    waitingStore.follow(stored.waiting, next.waiting) { all -> all.byLoginInOrder() }
            if (all) stored = next
            if (mailStore.follow(storedMail, next.mail) { it.byLogin() }) storedMail = next.mail
            all
        }
}

/** Whether other invitations of the mails can show in [next], beside what a change of the events does. */
private fun CopyState.mayAskOther(next: CopyState): Boolean = mail != next.mail || calendars !== next.calendars

/** Stores [next] unless the store has it, as it still holds [before]. False when it could not. */
private fun <T, K, V> DeviceStore<K, V>.follow(
    before: T,
    next: T,
    values: (T) -> Map<K, V>,
): Boolean = before == next || commit(values(next))

private fun List<WaitingChange>.byLoginInOrder(): Map<String, List<WaitingChange>> =
    mapIndexed { at, change -> change.copy(position = at) }.groupBy { it.loginId }

private fun <V> Map<String, Map<String, V>>.byAccount(): Map<AccountKey, V> =
    flatMap { (loginId, accounts) -> accounts.map { (id, mine) -> AccountKey(loginId, id) to mine } }.toMap()

private fun <V> Map<AccountKey, V>.byLogin(): Map<String, Map<String, V>> =
    entries
        .groupBy { it.key.loginId }
        .mapValues { (_, accounts) -> accounts.associate { it.key.accountId to it.value } }
