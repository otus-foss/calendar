package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** [account]'s calendars as its server said last. */
internal fun CopyState.calendarsOf(account: AccountKey): List<JsonObject> =
    calendars.filterKeys { it.account == account }.values.toList()

/** The calendars whose events the user may read, as their servers said last. */
internal fun CopyState.readableCalendars(): Set<CalendarKey> = calendars.filterValues { it.mayRead() }.keys

/**
 * The shown events without those of another user's account that no readable calendar holds any
 * more, such as after a share ends. The server's copy keeps them until a full read replaces it.
 */
internal fun CopyState.visibleEvents(): Map<EventKey, CalendarEvent> {
    val shown = shownEvents()
    val readable = readableCalendars()
    val hidden =
        shown.filter { (key, event) ->
            isShared(key.account) && event.calendarIds.none { CalendarKey(key.account, it) in readable }
        }
    return if (hidden.isEmpty()) shown else shown - hidden.keys
}

/**
 * Whether [now] lets the user read other calendars of [account] than the copy has. Only another
 * user's account can.
 */
internal fun CopyState.changesAccess(
    account: AccountKey,
    now: List<JsonObject>,
): Boolean = isShared(account) && calendarsOf(account).readableIds() != now.readableIds()

/** Whether another user shares [account]. The user may always read the calendars of their own. */
private fun CopyState.isShared(account: AccountKey): Boolean = accounts[account]?.own == false

private fun List<JsonObject>.readableIds(): Set<String> =
    filter { it.mayRead() }.mapNotNullTo(HashSet()) { it.text("id") }

private fun JsonObject.mayRead(): Boolean = allows("mayReadItems")

/** Whether the user has the [right] of `myRights` in this calendar. */
internal fun JsonObject.allows(right: String): Boolean = (this["myRights"] as? JsonObject)?.flag(right) == true

internal fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true
