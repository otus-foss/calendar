package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.SetResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Sends a change of a calendar. */
internal suspend fun CalendarAccountCalls.deliverCalendar(
    change: WaitingChange,
    copy: DeviceCopy,
): Delivery =
    when (val action = change.action) {
        is ChangeAction.Create -> create(change, action, copy)

        is ChangeAction.Update -> update(change, action.patch)

        ChangeAction.MakeDefault -> makeDefault(change)

        // The app does not delete calendars.
        is ChangeAction.Destroy -> refused()
    }

private suspend fun CalendarAccountCalls.create(
    change: WaitingChange,
    action: ChangeAction.Create,
    copy: DeviceCopy,
): Delivery = found(change, action) ?: createNew(change, action, copy)

/** What became of a calendar change that failed too often; null when the server never took it. */
internal suspend fun CalendarAccountCalls.calendarOutcomeOf(change: WaitingChange): Delivery? =
    (change.action as? ChangeAction.Create)?.let { found(change, it) }

/** What a create that got no answer made after all: a new calendar of its name. */
private suspend fun CalendarAccountCalls.found(
    change: WaitingChange,
    action: ChangeAction.Create,
): Delivery? {
    if (!change.sent) return null
    return try {
        val now = calendars()
        val name = action.properties.text("name")
        val mine = now.firstOrNull { it.text("name") == name && it.text("id") !in action.knownIds }
        mine?.text("id")?.let { change.made(it, now) }
    } catch (error: JmapException) {
        error.unread(here = true)
    }
}

private suspend fun CalendarAccountCalls.createNew(
    change: WaitingChange,
    action: ChangeAction.Create,
    copy: DeviceCopy,
): Delivery {
    if (!copy.noted { it.markingSent(change.id) }) return Delivery.Later(problem = null)
    val (set, read) = setCalendars(create = action.properties)
    val error = set.notCreated[CREATION]
    val id = set.createdId(CREATION)
    // Without the list, the new calendar joins the ones the account had.
    val had = copy.read().calendarsOf(change.account)
    return when {
        error != null -> refused(error)
        id == null -> Delivery.Unclear
        else -> change.made(id, readBack(read) ?: (had + created(action.properties, set)))
    }
}

private fun created(
    properties: JsonObject,
    set: SetResult,
) = JsonObject(properties + set.created.getValue(CREATION))

private fun WaitingChange.made(
    serverId: String,
    now: List<JsonObject>,
): Delivery =
    accepted(
        cache = { before -> replaceCalendars(account, before, now) },
        copy = { withCalendars(account, now).renaming(this@made, serverId) },
    )

private suspend fun CalendarAccountCalls.update(
    change: WaitingChange,
    patch: JsonObject,
): Delivery {
    val (set, read) = setCalendars(update = mapOf(change.target to patch))
    val error = set.notUpdated[change.target]
    return when {
        error != null -> refused(error)
        else -> readBack(read)?.let { change.shows(it, accepted = true) } ?: accepted { accepting(change) }
    }
}

private suspend fun CalendarAccountCalls.makeDefault(change: WaitingChange): Delivery {
    val (_, read) = setCalendars(makeDefault = change.target)
    // Without the list nobody knows whether the pick stood, so it is sent again.
    val now = readBack(read) ?: return Delivery.Unread
    // A server that cannot do it says nothing, so the calendar itself tells.
    val calendar = now.firstOrNull { it.text("id") == change.target }
    val isDefault = (calendar?.get(IS_DEFAULT) as? JsonPrimitive)?.booleanOrNull == true
    return change.shows(now, accepted = isDefault)
}

private fun WaitingChange.shows(
    now: List<JsonObject>,
    accepted: Boolean,
): Delivery =
    Delivery.Answered(
        accepted,
        cache = { before -> replaceCalendars(account, before, now) },
        copy = { withCalendars(account, now) },
    )
