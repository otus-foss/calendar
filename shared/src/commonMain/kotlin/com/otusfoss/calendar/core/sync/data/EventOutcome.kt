package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType

/**
 * What became of [change], which went out before without an answer. Null when the server did not take
 * it, or when it never went out. As long as the server does not say, the change is neither done nor
 * refused.
 */
internal suspend fun CalendarAccountCalls.outcomeOf(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery? {
    if (!change.sent) return null
    return try {
        val serverId = copy.read().serverId(change.account, change.target)
        when (val action = change.action) {
            is ChangeAction.Create -> found(change, copy.read())?.let { change.shows(it) }
            is ChangeAction.Update -> outcomeOf(change, action, eventNow(serverId).list.firstOrNull(), serverId)
            is ChangeAction.Destroy -> if (eventNow(serverId).list.isEmpty()) change.gone(serverId, true) else null
            ChangeAction.MakeDefault -> null
        }
    } catch (error: JmapException) {
        error.delivery().takeUnless { it is Delivery.Answered } ?: Delivery.Unclear
    }
}

private fun outcomeOf(
    change: WaitingChange,
    action: ChangeAction.Update,
    now: CalendarEvent?,
    serverId: String,
): Delivery? =
    when {
        // An ending that took everything out left no event to look at.
        now == null -> change.gone(serverId, accepted = action.endsBefore != null, keepsMade = true)

        now.json.holds(action.patch.fittedTo(now.json)) || action.foldedIntoSeries(now.json) -> change.shows(now)

        else -> null
    }

/** The event [serverId], with the state of the account's events. */
internal suspend fun CalendarAccountCalls.eventNow(serverId: String): GetResult<CalendarEvent> =
    connection.call(GetMethod(CalendarEventType, accountId, JmapIds.Of(listOf(serverId))))

/** The event a create that got no answer made after all. */
private suspend fun CalendarAccountCalls.found(
    change: WaitingChange,
    state: CopyState,
): CalendarEvent? = change.uid()?.let { uid -> eventsWithUid(uid).firstOrNull { state.isMadeBy(change, it) } }
