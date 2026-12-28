package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.calendar.core.sync.domain.RefusedForm
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.bareAddress
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * A saved login, by the [name] the user gave it; [synced] once a sync of it has finished. [unread]
 * while the device's copy of it could not be read, so a sync must not trust the saved states.
 */
internal data class StoredLogin(
    val name: String,
    val synced: Boolean = false,
    val unread: Boolean = false,
) {
    /** Whether the device has all of it, so what is not here is not at its server either. */
    val isRead: Boolean get() = synced && !unread
}

/** One JMAP account that holds calendars. [own] is the login's own, the others are shared with it. */
@Serializable
internal data class StoredAccount(
    val id: String,
    val name: String = "",
    val own: Boolean = true,
    val readOnly: Boolean = false,
    val mayCreateCalendar: Boolean = false,
    /** The addresses the user takes part in events as, the default first. */
    val addresses: List<String> = emptyList(),
    /** The name that goes with the default address. */
    val userName: String = "",
)

/** Someone who takes part, or invites, under [address] and, when it is known, [name]. */
internal fun identityOf(
    address: String,
    name: String = "",
): ParticipantIdentity = ParticipantIdentity(id = "", name = name, calendarAddress = "mailto:" + address.bareAddress())

/**
 * Everything the device knows: the server's objects as last read or confirmed, and the changes
 * that wait to reach it. It is immutable, so one publish swaps a change for the server's object.
 */
internal data class CopyState(
    /** Whether the device's copy has been read. */
    val read: Boolean = false,
    /** Whether the saved logins could not be listed, so there may be some that [logins] lacks. */
    val loginsUnread: Boolean = false,
    /** In the order the logins were saved. */
    val logins: Map<String, StoredLogin> = emptyMap(),
    val accounts: Map<AccountKey, StoredAccount> = emptyMap(),
    val calendars: Map<CalendarKey, JsonObject> = emptyMap(),
    /** By the key of this device, which for an event made here is not the server's id. */
    val events: Map<EventKey, CalendarEvent> = emptyMap(),
    /** The device id of each event made here, by account, then server id. */
    val names: Map<AccountKey, Map<String, String>> = emptyMap(),
    /** The device id each calendar named in this process had, by the key the server gave it. */
    val formerIds: Map<CalendarKey, String> = emptyMap(),
    /** What the user's own mail asks, by account. */
    val mail: Map<AccountKey, MailInvitations> = emptyMap(),
    val waiting: List<WaitingChange> = emptyList(),
    /** Changes of this process the server turned down, or that went with one it did. */
    val refused: Set<String> = emptySet(),
    /** Changes a caller waits for, which tells the user itself when they are refused. */
    val awaited: Set<String> = emptySet(),
    /** Refusals nobody was told, by the change's id. They are saved, so none is lost. */
    val unheard: Map<String, RefusedChange> = emptyMap(),
    /** The forms of refused changes, which say more than [unheard]. They are saved too. */
    val refusedForms: List<RefusedForm> = emptyList(),
    val running: Boolean = false,
    val problem: SyncProblem? = null,
    val failed: Set<String> = emptySet(),
) {
    val status: SyncStatus
        get() =
            SyncStatus(
                running,
                loaded = logins.values.any { it.synced },
                problem,
                failed,
                connected = !read || loginsUnread || logins.isNotEmpty(),
                complete = !loginsUnread && logins.values.all { it.synced },
            )

    /** Whether all the device keeps was read, so what is not here is not kept. */
    val allRead: Boolean get() = !loginsUnread && logins.values.none { it.unread }

    /** The id [account]'s server knows the object [target] of this device by. */
    fun serverId(
        account: AccountKey,
        target: String,
    ): String = names[account]?.entries?.firstOrNull { it.value == target }?.key ?: target

    /** The key of [account]'s event that its server knows as [serverId]. */
    fun eventKey(
        account: AccountKey,
        serverId: String,
    ): EventKey = EventKey(account, names[account]?.get(serverId) ?: serverId)

    /** The ids [account]'s server knows its events by. */
    fun serverIds(account: AccountKey): Set<String> {
        val serverIds = names[account].orEmpty().entries.associate { it.value to it.key }
        return events.keys.filter { it.account == account }.mapTo(HashSet()) { serverIds[it.id] ?: it.id }
    }

    /** [account]'s events as its server said last. */
    fun eventsOf(account: AccountKey): List<CalendarEvent> = events.filterKeys { it.account == account }.values.toList()

    /** What became of the changes [ids]. */
    fun resultOf(ids: Collection<String>): ChangeResult =
        when {
            ids.any { it in refused } -> ChangeResult.Refused
            waiting.any { it.id in ids } -> ChangeResult.Waiting
            else -> ChangeResult.Saved
        }
}
