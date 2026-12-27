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
    if (before.changesAccess(account, now)) putValue(eventStateName(account.accountId), null)
}

internal fun CacheWrite.putEvents(
    accountId: String,
    events: List<CalendarEvent>,
) = events.forEach { event ->
    val id = event.id ?: return@forEach
    put(CacheKind.Event, CachedObject(accountId, id, event.json.toString()))
}

/** Takes out everything of an account that is gone. */
internal fun CacheWrite.dropAccount(accountId: String) {
    clear(CacheKind.Calendar, accountId)
    clear(CacheKind.Event, accountId)
    putValue(eventStateName(accountId), null)
}

/** The name of the value that holds [accountId]'s `CalendarEvent` state. */
internal fun eventStateName(accountId: String) = "eventState:$accountId"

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

/**
 * Saves [changes]; a disk that cannot keeps its old copy, and the next sync tries again. False when
 * it did not, since what came from the server shows without the copy.
 */
internal suspend fun CalendarCache.save(
    loginId: String,
    changes: CacheWrite.() -> Unit,
): Boolean =
    try {
        write(loginId, changes)
        true
    } catch (expected: CacheStorageException) {
        false
    }

/** The set value that says a sync of the login has finished. */
internal const val SYNCED = "synced"

/** The name of the value that holds a login's accounts. */
internal const val ACCOUNTS = "accounts"
internal val AccountList = ListSerializer(StoredAccount.serializer())
