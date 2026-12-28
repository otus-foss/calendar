package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import kotlinx.serialization.json.JsonObject

/**
 * Sends a change of an event, unless the server took it before and only the answer was lost. [reach]
 * gives the calls for another account.
 */
internal suspend fun CalendarAccountCalls.deliverEvent(
    change: WaitingChange,
    copy: DeviceCopy,
    reach: suspend (AccountKey) -> CalendarAccountCalls?,
): Delivery = outcomeOf(change, copy) ?: send(change, copy, reach)

private suspend fun CalendarAccountCalls.send(
    change: WaitingChange,
    copy: DeviceCopy,
    reach: suspend (AccountKey) -> CalendarAccountCalls?,
): Delivery {
    val serverId = copy.read().serverId(change.account, change.target)
    return when (val action = change.action) {
        is ChangeAction.Create -> {
            unmade(change, copy)
                ?: action.split?.let { createSplit(change, action, it, copy, reach) }
                ?: action.moved?.let { createMoved(change, action, it, copy, reach) }
                ?: answerStored(change, copy)
                ?: calledOff(change, copy)
                ?: create(change, action.properties, copy)
        }

        is ChangeAction.Update -> {
            update(change, serverId, action, copy)
        }

        is ChangeAction.Destroy -> {
            destroy(change, action, serverId, copy)
        }

        ChangeAction.MakeDefault -> {
            refused()
        }
    }
}

/**
 * A create the server does not have, which a destroy that may go takes back: both are dropped with
 * what is between them, so nobody is invited to an event and called off again. Null otherwise.
 */
private suspend fun unmade(
    create: WaitingChange,
    copy: DeviceCopy,
): Delivery? {
    val ids = copy.read().waiting.takenBack(create) ?: return null
    return accepted { without(ids) }
}

/** With [state], only while no event of the account changed since then. */
internal suspend fun CalendarAccountCalls.create(
    change: WaitingChange,
    properties: JsonObject,
    copy: DeviceCopy,
    state: String? = null,
): Delivery {
    if (!copy.noted { it.markingSent(change.id) }) return Delivery.Later(problem = null)
    val (set, _) = setEvents(create = properties, notify = change.notify, ifInState = state)
    val error = set.notCreated[CREATION]
    val id = set.createdId(CREATION)
    return when {
        error != null -> {
            refused(error)
        }

        id == null -> {
            Delivery.Unclear
        }

        // The event is made, so a failed read back falls on what was sent and what the server set.
        else -> {
            change.shows(
                readBack { events(listOf(id)).firstOrNull() }
                    ?: CalendarEvent(JsonObject(properties + set.created.getValue(CREATION))),
            )
        }
    }
}

/** Sends a patch. One that concerns a series' dates or a guest is first compared with what they are now. */
private suspend fun CalendarAccountCalls.update(
    change: WaitingChange,
    serverId: String,
    action: ChangeAction.Update,
    copy: DeviceCopy,
): Delivery {
    val compared = action.datesBefore != null || action.endsBefore != null || action.people.isNotEmpty()
    if (!compared) return patch(change, serverId, action.patch, copy)
    val answer = eventNow(serverId)
    val now = answer.list.firstOrNull()
    val patch = now?.let { action.comparedWith(it) }
    return when {
        now == null -> change.gone(serverId, accepted = false)
        patch == null -> change.shows(now, accepted = false)
        action.leavesNothingOf(now) -> remove(change, serverId, copy, answer.state)
        now.json.holds(patch) -> change.shows(now)
        else -> patch(change, serverId, patch, copy, answer.state)
    }
}

/** With [state], only while no event of the account changed since then. */
private suspend fun CalendarAccountCalls.patch(
    change: WaitingChange,
    serverId: String,
    patch: JsonObject,
    copy: DeviceCopy,
    state: String? = null,
): Delivery {
    copy.update { it.markingSent(change.id) }
    val (set, read) = setEvents(update = mapOf(serverId to patch), notify = change.notify, ifInState = state)
    val error = set.notUpdated[serverId]
    val now = if (error == null) readBack(read) else null
    return when {
        error?.type == NOT_FOUND -> change.gone(serverId, accepted = false)
        error != null -> refused(error)
        now == null -> accepted { accepting(change.copy(action = ChangeAction.Update(patch))) }
        else -> now.firstOrNull()?.let { change.shows(it) } ?: change.gone(serverId, accepted = true)
    }
}

private suspend fun CalendarAccountCalls.destroy(
    change: WaitingChange,
    action: ChangeAction.Destroy,
    serverId: String,
    copy: DeviceCopy,
): Delivery {
    val answer = if (action.single || action.copied != null) eventNow(serverId) else null
    val now = answer?.list?.firstOrNull()
    // A change that nobody was asked about never goes to a whole series, and an original that
    // others changed since its copy was made stays, so the move is taken back.
    val spared =
        now?.takeIf { (action.single && it.isRecurring) || (action.copied != null && it.json != action.copied) }
    return if (spared != null) {
        change.shows(spared, accepted = false)
    } else {
        remove(change, serverId, copy, answer?.state)
    }
}

/** With [state], only while no event of the account changed since then. */
private suspend fun CalendarAccountCalls.remove(
    change: WaitingChange,
    serverId: String,
    copy: DeviceCopy,
    state: String?,
): Delivery {
    copy.update { it.markingSent(change.id) }
    val (set, _) = setEvents(destroy = serverId, notify = change.notify, ifInState = state)
    val error = set.notDestroyed[serverId]
    // Already gone is what the change asked for.
    return if (error == null || error.type == NOT_FOUND) change.gone(serverId, accepted = true) else refused(error)
}

/** The server has [event], under the id it gave it when this created it. */
internal fun WaitingChange.shows(
    event: CalendarEvent,
    accepted: Boolean = true,
): Delivery {
    val serverId = event.id ?: return Delivery.Unclear
    val create = takeIf { action is ChangeAction.Create }
    return Delivery.Answered(
        accepted,
        cache = { putEvents(accountId, listOf(event)) },
        copy = {
            val named = create?.let { naming(account, serverId, it) } ?: this
            named.withEvents(account, listOf(event), emptyList())
        },
    )
}

/**
 * The server no longer has the event, so the device drops it too. With [keepsMade], a refusal leaves
 * alone what the same save made.
 */
internal fun WaitingChange.gone(
    serverId: String,
    accepted: Boolean,
    keepsMade: Boolean = false,
): Delivery =
    Delivery.Answered(
        accepted,
        cache = { remove(CacheKind.Event, accountId, listOf(serverId)) },
        copy = {
            val without = withEvents(account, emptyList(), listOf(serverId))
            if (keepsMade) without.keepingMade(id) else without
        },
    )
