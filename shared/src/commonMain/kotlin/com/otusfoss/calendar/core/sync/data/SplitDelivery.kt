package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.JmapException

/**
 * Creates the later part of the series [source] names, from what that series is now, so that a date
 * others cancelled or changed since comes along as it is. Nothing went out yet when that cannot be
 * done, so nobody hears of a split that is refused.
 */
internal suspend fun CalendarAccountCalls.createSplit(
    change: WaitingChange,
    action: ChangeAction.Create,
    source: SplitSource,
    copy: DeviceCopy,
    reach: suspend (AccountKey) -> CalendarAccountCalls?,
): Delivery {
    val here = source.account == change.account
    val series =
        try {
            val there = if (here) this else reach(source.account)
            there?.eventNow(copy.read().serverId(source.account, source.target))
        } catch (error: JmapException) {
            return error.unread(here)
        }
    val properties = series?.list?.firstOrNull()?.let { action.splitFrom(it, asksAgain = change.notify) }
    return if (properties == null) refused() else create(change, properties, copy, series.state.takeIf { here })
}

/**
 * Creates the copy of an event that moves to another account from what the event is now, so that what
 * others changed since comes along. The delete of the original waits for this.
 */
internal suspend fun CalendarAccountCalls.createMoved(
    change: WaitingChange,
    action: ChangeAction.Create,
    source: MoveSource,
    copy: DeviceCopy,
    reach: suspend (AccountKey) -> CalendarAccountCalls?,
): Delivery {
    val there =
        try {
            reach(source.account)?.eventNow(copy.read().serverId(source.account, source.target))
        } catch (expected: JmapException) {
            return Delivery.Unread
        }
    val properties = there?.list?.firstOrNull()?.let { action.movedFrom(it) }
    return if (properties == null) refused() else create(change, properties, copy)
}

/** A failed reading [here], in the account of the change, may say that its server takes nothing now. */
private fun JmapException.unread(here: Boolean): Delivery {
    val delivery = delivery()
    val stops = delivery is Delivery.Later || delivery is Delivery.Blocked
    return if (here && stops) delivery else Delivery.Unread
}
