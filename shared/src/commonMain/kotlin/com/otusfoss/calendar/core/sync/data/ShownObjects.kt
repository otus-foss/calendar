package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.calendarPatch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Every event as it shows: the server's copy with the waiting changes laid over it in order. With
 * nothing waiting it is the copy itself, so thousands of events cost nothing.
 */
internal fun CopyState.shownEvents(): Map<EventKey, CalendarEvent> {
    val changes = waiting.filter { it.kind == ObjectKind.Event }
    if (changes.isEmpty()) return events
    val shown = HashMap(events)
    changes.forEach { change ->
        val key = change.eventKey
        when (val action = change.action) {
            is ChangeAction.Create -> placeCreated(shown, change, action)
            is ChangeAction.Update -> shown[key]?.let { shown[key] = CalendarEvent(it.json.patched(action.patch)) }
            is ChangeAction.Destroy -> shown.remove(key)
            ChangeAction.MakeDefault -> Unit
        }
    }
    return shown
}

/** Lays the event [change] creates over [shown]. */
private fun CopyState.placeCreated(
    shown: MutableMap<EventKey, CalendarEvent>,
    change: WaitingChange,
    create: ChangeAction.Create,
) {
    // An event that came meanwhile, as after an answer in Mail, is the meeting that was answered.
    if (change.answersMail) {
        shown.entries.removeAll { it.key.account == change.account && answers(change, it.value) }
    }
    shown[change.eventKey] = CalendarEvent(create.properties)
}

/** Every calendar as it shows, with the waiting changes laid over the server's copy. */
internal fun CopyState.shownCalendars(): Map<CalendarKey, JsonObject> {
    val changes = waiting.filter { it.kind == ObjectKind.Calendar }
    if (changes.isEmpty()) return calendars
    return changes.fold(calendars) { shown, change ->
        val key = CalendarKey(change.account, change.target)
        when (val action = change.action) {
            is ChangeAction.Create -> shown + (key to action.pending(change.target))
            is ChangeAction.Update -> shown[key]?.let { shown + (key to it.patched(action.patch)) } ?: shown
            is ChangeAction.Destroy -> shown - key
            ChangeAction.MakeDefault -> shown.withDefault(key)
        }
    }
}

/** A calendar the server has not named yet, as it will likely make it: shown, under its device id. */
private fun ChangeAction.Create.pending(deviceId: String): JsonObject {
    val shown = calendarPatch { shown(true) }
    return JsonObject(shown + properties + ("id" to JsonPrimitive(deviceId)))
}

private fun Map<CalendarKey, JsonObject>.withDefault(default: CalendarKey): Map<CalendarKey, JsonObject> =
    mapValues { (key, calendar) ->
        if (key.account != default.account) {
            calendar
        } else {
            JsonObject(calendar + (IS_DEFAULT to JsonPrimitive(key == default)))
        }
    }

internal const val IS_DEFAULT = "isDefault"
