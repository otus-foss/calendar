package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CachedObject
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.storage.decodedOrNull
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

/** What the cache keeps of one login. */
internal class KeptLogin(
    val accounts: List<StoredAccount> = emptyList(),
    val calendars: List<Pair<String, JsonObject>> = emptyList(),
    val events: List<Pair<String, CalendarEvent>> = emptyList(),
    val synced: Boolean = false,
    /** Whether the cache or a part of it could not be read, so accounts or calendars may be missing. */
    val unread: Boolean = false,
)

/**
 * What the cache kept of [loginId], read on [work]; nothing when it cannot be read. An account with
 * events that do not show, because a row no longer opens or reads or the account itself is not
 * listed, loses its event state, so the next sync reads it in full. A login whose accounts or
 * calendars do not all show counts as unread until then.
 */
internal suspend fun CalendarCache.kept(
    loginId: String,
    work: CoroutineContext,
): KeptLogin =
    try {
        val listed = value(loginId, ACCOUNTS)?.decodedOrNull(AccountList)
        val accounts = listed.orEmpty()
        val hidden = mutableSetOf<String>()
        val calendarRows = readAll(loginId, CacheKind.Calendar, hidden::add)
        val unopened = mutableSetOf<String>()
        val eventRows = readAll(loginId, CacheKind.Event, unopened::add)
        val synced = value(loginId, SYNCED) != null
        val calendars = withContext(work) { calendarRows.parsed { it } }
        val events = withContext(work) { eventRows.parsed(::CalendarEvent) }
        val known = accounts.map { it.id }.toSet()
        val unlisted = events.read.map { it.first }.toSet() - known
        hidden += calendars.unread + unlisted + (calendars.read.map { it.first } - known)
        forgetStates(loginId, unopened + events.unread + unlisted)
        val unread = hidden.isNotEmpty() || (synced && listed == null)
        KeptLogin(accounts, calendars.read, events.read, synced, unread)
    } catch (expected: CacheStorageException) {
        KeptLogin(unread = true)
    }

/** With what [kept] holds of [login]. What the state has of it already is newer, so that stays. */
internal fun CopyState.withKept(
    login: JmapLogin,
    kept: KeptLogin,
): CopyState {
    val keys = kept.accounts.associate { it.id to AccountKey(login.id, it.id) }
    val mine =
        kept.events.mapNotNull { (accountId, event) ->
            val account = keys[accountId] ?: return@mapNotNull null
            event.id?.let { eventKey(account, it) to event }
        }
    val theirs =
        kept.calendars.mapNotNull { (accountId, calendar) ->
            val account = keys[accountId] ?: return@mapNotNull null
            calendar.text("id")?.let { CalendarKey(account, it) to calendar }
        }
    val synced = kept.synced || logins[login.id]?.synced == true
    return copy(
        logins = logins + (login.id to StoredLogin(login.name, synced, kept.unread)),
        accounts = kept.accounts.associateBy { AccountKey(login.id, it.id) } + accounts,
        calendars = theirs.toMap() + calendars,
        events = mine.toMap() + events,
    )
}

/** The rows that read as [T], by account, and the accounts with a row that did not. */
private class Parsed<T>(
    val read: List<Pair<String, T>>,
    val unread: Set<String>,
)

private suspend fun <T> List<CachedObject>.parsed(make: (JsonObject) -> T): Parsed<T> =
    coroutineScope {
        val unread = HashSet<String>()
        val read =
            mapNotNull { row ->
                ensureActive()
                val json = row.json.decodedOrNull(JsonObject.serializer())
                if (json == null) unread.add(row.accountId)
                json?.let { row.accountId to make(it) }
            }
        Parsed(read, unread)
    }

private suspend fun CalendarCache.forgetStates(
    loginId: String,
    accountIds: Set<String>,
) {
    if (accountIds.isEmpty()) return
    save(loginId) { accountIds.forEach { putValue(eventStateName(it), null) } }
}
