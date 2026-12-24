package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey

/** [ids] and every change that only makes sense after one of them. */
internal fun CopyState.withDependents(ids: Set<String>): Set<String> {
    var gone = waiting.filter { it.id in ids }
    var found = gone
    while (found.isNotEmpty()) {
        val goneIds = gone.mapTo(HashSet()) { it.id }
        // What was made by a create that will never happen cannot be changed either.
        val unmade = gone.filter { it.action is ChangeAction.Create }.mapTo(HashSet()) { it.ref }
        found = waiting.filter { it.id !in goneIds && (it.needs in goneIds || it.ref in unmade) }
        gone = gone + found
    }
    return gone.mapTo(HashSet()) { it.id }
}

/** With [changes] at the end of the queue. A login that was removed takes none. */
internal fun CopyState.adding(changes: List<WaitingChange>): CopyState {
    val unknown = changes.filter { it.loginId !in logins }.mapTo(HashSet()) { it.id }
    val next = copy(waiting = waiting + changes)
    return if (unknown.isEmpty()) next else next.refusing(unknown)
}

/** Without the changes [ids], which the server has taken. */
internal fun CopyState.without(ids: Set<String>): CopyState = copy(waiting = waiting.filterNot { it.id in ids })

/**
 * Takes back the changes [ids] and those that depend on them, as refused. With no caller waiting
 * for any of them, [ids] are kept to be told; what depended on them needs no word of its own.
 */
internal fun CopyState.refusing(ids: Set<String>): CopyState {
    val gone = withDependents(ids)
    val told = gone.any { it in awaited }
    val forms = waiting.filter { it.id in gone }.forms()
    // A form that is offered again tells the refusal itself.
    val news = if (told || forms.isNotEmpty()) emptyList() else waiting.filter { it.id in ids }
    val rest = takingBack(gone)
    return rest.copy(
        waiting = rest.waiting + deletesAfter(gone),
        refused = refused + gone,
        unheard = unheard + news.associate { it.id to it.refusedAs() },
        refusedForms = refusedForms + forms,
    )
}

/** The uid of the event this creates; null when it is not a create. */
internal fun WaitingChange.uid(): String? = (action as? ChangeAction.Create)?.properties?.text("uid")

/** Records that the server made [create]'s event and calls it [serverId]. */
internal fun CopyState.naming(
    account: AccountKey,
    serverId: String,
    create: WaitingChange,
): CopyState {
    val mine = names[account].orEmpty() + (serverId to create.target)
    // The event may show under the server's id already, as one that was answered in Mail meanwhile.
    val known = EventKey(account, serverId)
    return without(setOf(create.id)).copy(
        names = names + (account to mine),
        events = if (known in events) events - known else events,
    )
}

/** Marks the change [id] as gone out. A create notes what its account already had, which it cannot be. */
internal fun CopyState.markingSent(id: String): CopyState =
    copy(waiting = waiting.map { if (it.id == id && !it.sent) markedSent(it) else it })

private fun CopyState.markedSent(change: WaitingChange): WaitingChange {
    val create = change.action as? ChangeAction.Create ?: return change.copy(sent = true)
    val had =
        when (change.kind) {
            ObjectKind.Event -> {
                events
                    .filter { (key, event) -> key.account == change.account && event.uid == change.uid() }
                    .mapNotNull { it.value.id }
            }

            ObjectKind.Calendar -> {
                calendars.keys.filter { it.account == change.account }.map { it.id }
            }
        }
    return change.copy(sent = true, action = create.copy(knownIds = had.toSet()))
}

/** After the server named the calendar [create] made: what waits for it goes by [serverId]. */
internal fun CopyState.renaming(
    create: WaitingChange,
    serverId: String,
): CopyState =
    without(setOf(create.id)).let { rest ->
        rest.copy(
            waiting = rest.waiting.map { if (it.ref == create.ref) it.copy(target = serverId) else it },
            formerIds = formerIds + (CalendarKey(create.account, serverId) to create.target),
        )
    }

/** With [change] folded into the server's copy, for when the server took it but did not say how. */
internal fun CopyState.accepting(change: WaitingChange): CopyState {
    val only = copy(waiting = listOf(change))
    return copy(events = only.shownEvents(), calendars = only.shownCalendars())
}
