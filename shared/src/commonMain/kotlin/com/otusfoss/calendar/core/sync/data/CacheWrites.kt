package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.cache.CachedObject
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

internal fun CacheWrite.putAccounts(accounts: List<StoredAccount>) =
    putValue(ACCOUNTS, JmapJson.encodeToString(AccountList, accounts))

/**
 * Makes [now] the calendars of [account], which [before] still has as they were. Access that was
 * given or taken away changes no event, so the event state goes in the same write and the next sync
 * reads the account in full.
 */
internal fun CacheWrite.replaceCalendars(
    account: AccountKey,
    before: CopyState,
    now: List<JsonObject>,
) {
    clear(CacheKind.Calendar, account.accountId)
    now.forEach { calendar ->
        val id = calendar.text("id") ?: return@forEach
        put(CacheKind.Calendar, CachedObject(account.accountId, id, calendar.toString()))
    }
    if (before.changesAccess(account, now)) putEventState(account.accountId, null)
}

internal fun CacheWrite.putEvents(
    accountId: String,
    events: List<CalendarEvent>,
) = events.forEach { event ->
    val id = event.id ?: return@forEach
    put(CacheKind.Event, CachedObject(accountId, id, event.json.toString()))
}

/** Makes [events] all that is kept of the account's events, as they were at [state]. */
internal fun CacheWrite.replaceEvents(
    accountId: String,
    events: List<CalendarEvent>,
    state: String?,
) {
    clear(CacheKind.Event, accountId)
    putEvents(accountId, events)
    putEventState(accountId, state)
}

/**
 * Saves that every event of the account was read as it was at [state]. With null, the next sync reads the
 * account in full.
 */
internal fun CacheWrite.putEventState(
    accountId: String,
    state: String?,
) {
    putValue(eventStateName(accountId), state)
    putValue(firstReadName(accountId), null)
}

/** Takes out everything of an account that is gone. */
internal fun CacheWrite.dropAccount(accountId: String) {
    clear(CacheKind.Calendar, accountId)
    clear(CacheKind.Event, accountId)
    putEventState(accountId, null)
}

/** The name of the value that holds [accountId]'s `CalendarEvent` state. */
internal fun eventStateName(accountId: String) = "eventState:$accountId"

/**
 * The name of the value that holds the state [accountId]'s events are read from while the first
 * reading of them goes on. It is only there while some may be missing.
 */
internal fun firstReadName(accountId: String) = "firstRead:$accountId"

/** The value saved under [key]; null when there is none or the cache cannot be read. */
internal suspend fun CalendarCache.readValue(
    loginId: String,
    key: String,
): String? =
    try {
        value(loginId, key)
    } catch (expected: CacheStorageException) {
        null
    }

/** Saves [changes]. False when the disk cannot: it keeps its old copy, and the next sync tries again. */
internal suspend fun CalendarCache.save(
    loginId: String,
    changes: CacheWrite.() -> Unit,
): Boolean =
    try {
        write(loginId, changes)
        true
    } catch (expected: CacheStorageException) {
        // What came from the server shows without the copy.
        false
    }

/** The set value that says a sync of the login has finished. */
internal const val SYNCED = "synced"

/** The name of the value that holds a login's accounts. */
internal const val ACCOUNTS = "accounts"
internal val AccountList = ListSerializer(StoredAccount.serializer())
