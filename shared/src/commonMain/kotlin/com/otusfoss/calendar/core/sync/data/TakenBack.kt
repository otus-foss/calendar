package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.events.domain.EventKey
import kotlinx.serialization.json.JsonObject

/**
 * Without the changes [ids], which the server never gets. Those that stay may have written into
 * what only one of these had made, so each is made to fit the event it now applies to.
 */
internal fun CopyState.takingBack(ids: Set<String>): CopyState {
    val rest = without(ids)
    // Each event as the changes before the next one leave it.
    val shown = HashMap<EventKey, JsonObject>()
    val fitted = ArrayList<WaitingChange>()
    for (change in rest.waiting) {
        val key = change.eventKey.takeIf { change.kind == ObjectKind.Event }
        val action = change.action
        if (key != null && action is ChangeAction.Create) shown[key] = action.properties
        val event = key?.let { shown[it] ?: rest.events[it]?.json }
        if (key == null || event == null || action !is ChangeAction.Update) {
            fitted += change
        } else {
            val patch = action.patch.fittedTo(event)
            shown[key] = event.patched(patch)
            // A change with nothing left to say is not sent.
            if (patch.isNotEmpty() || action.patch.isEmpty()) {
                fitted += change.copy(action = action.with(patch, event))
            }
        }
    }
    return rest.copy(waiting = fitted)
}

/** This with [patch], which was made to fit [event]. */
private fun ChangeAction.Update.with(
    patch: JsonObject,
    event: JsonObject,
): ChangeAction = if (patch == this.patch) this else copy(patch = patch, datesBefore = event.datesBefore(patch))

/**
 * The deletes that the refusal of [ids] calls for. None for an event whose create is among them,
 * since the server never made it.
 */
internal fun CopyState.deletesAfter(ids: Set<String>): List<WaitingChange> {
    val refused = waiting.filter { it.id in ids }
    val unmade = refused.filter { it.action is ChangeAction.Create }.mapTo(HashSet()) { it.ref }
    return refused.flatMap { it.onRefusal }.filterNot { it.ref in unmade }
}

/**
 * With what the save of the change [id] made left alone if it is refused. For when nobody can say
 * whether the server took it, since what it made may be all that is left.
 */
internal fun CopyState.keepingMade(id: String): CopyState =
    copy(waiting = waiting.map { if (it.id == id) it.copy(onRefusal = emptyList()) else it })
