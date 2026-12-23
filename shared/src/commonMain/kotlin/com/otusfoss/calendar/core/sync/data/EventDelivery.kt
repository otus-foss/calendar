package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.serialization.json.JsonObject

/** Sends a change of an event. */
internal suspend fun CalendarAccountCalls.deliverEvent(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery {
    val serverId = copy.read().serverId(change.account, change.target)
    return when (val action = change.action) {
        is ChangeAction.Create -> create(change, action, copy)
        is ChangeAction.Update -> update(change, serverId, action.patch)
        ChangeAction.Destroy -> destroy(change, serverId)
        ChangeAction.MakeDefault -> refused()
    }
}

private suspend fun CalendarAccountCalls.create(
    change: WaitingChange,
    action: ChangeAction.Create,
    copy: DeviceCopy,
): Delivery = found(change, action)?.let { change.shows(it) } ?: unmade(change, copy) ?: createNew(change, action, copy)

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

/** The event a create that got no answer made after all. */
private suspend fun CalendarAccountCalls.found(
    change: WaitingChange,
    action: ChangeAction.Create,
): CalendarEvent? =
    change.uid()?.takeIf { change.sent }?.let { uid ->
        eventsWithUid(uid).firstOrNull { it.id !in action.knownIds }
    }

private suspend fun CalendarAccountCalls.createNew(
    change: WaitingChange,
    action: ChangeAction.Create,
    copy: DeviceCopy,
): Delivery {
    copy.update { it.markingSent(change.id) }
    val (set, _) = setEvents(create = action.properties, notify = change.notify)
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
                    ?: CalendarEvent(JsonObject(action.properties + set.created.getValue(CREATION))),
            )
        }
    }
}

private suspend fun CalendarAccountCalls.update(
    change: WaitingChange,
    serverId: String,
    patch: JsonObject,
): Delivery {
    val (set, read) = setEvents(update = mapOf(serverId to patch), notify = change.notify)
    val error = set.notUpdated[serverId]
    val now = if (error == null) readBack(read) else null
    return when {
        error?.type == NOT_FOUND -> change.gone(serverId, accepted = false)
        error != null -> refused(error)
        now == null -> accepted { accepting(change) }
        else -> now.firstOrNull()?.let { change.shows(it) } ?: change.gone(serverId, accepted = true)
    }
}

private suspend fun CalendarAccountCalls.destroy(
    change: WaitingChange,
    serverId: String,
): Delivery {
    val (set, _) = setEvents(destroy = serverId, notify = change.notify)
    val error = set.notDestroyed[serverId]
    // Already gone is what the change asked for.
    return if (error == null || error.type == NOT_FOUND) change.gone(serverId, accepted = true) else refused(error)
}

/** The server has [event], under the id it gave it when this created it. */
private fun WaitingChange.shows(event: CalendarEvent): Delivery {
    val serverId = event.id ?: return Delivery.Unclear
    val create = takeIf { action is ChangeAction.Create }
    return accepted(
        cache = { putEvents(accountId, listOf(event)) },
        copy = {
            val named = create?.let { naming(account, serverId, it) } ?: this
            named.withEvents(account, listOf(event), emptyList())
        },
    )
}

/** The server no longer has the event, so the device drops it too. */
private fun WaitingChange.gone(
    serverId: String,
    accepted: Boolean,
): Delivery =
    Delivery.Answered(
        accepted,
        cache = { remove(CacheKind.Event, accountId, listOf(serverId)) },
        copy = { withEvents(account, emptyList(), listOf(serverId)) },
    )
