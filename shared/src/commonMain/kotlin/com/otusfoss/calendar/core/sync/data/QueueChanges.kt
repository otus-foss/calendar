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
    val all = gone.mapTo(HashSet()) { it.id }
    // Also the end of a series that goes only because its new series does.
    val cut = carryingCut(all) - all
    return if (cut.isEmpty()) all else withDependents(all + cut)
}

/**
 * The later changes that write the rule of a series one of [ids] ends, as it was with that end in it.
 * Without the ending they would still end it.
 */
internal fun CopyState.carryingCut(ids: Set<String>): Set<String> =
    waiting
        .filter { it.id in ids && it.endsSeries }
        .flatMap { cut -> waiting.takeLastWhile { it.id != cut.id }.filter { it.eventKey == cut.eventKey } }
        .filter { it.writesRule }
        .mapTo(HashSet()) { it.id }

private val WaitingChange.endsSeries: Boolean get() = (action as? ChangeAction.Update)?.endsBefore != null

private val WaitingChange.writesRule: Boolean
    get() = !endsSeries && "recurrenceRule" in (action as? ChangeAction.Update)?.patch.orEmpty()

/**
 * With [changes] at the end of the queue. A login that was removed takes none. An event that one of
 * them writes to is no longer only what an earlier save made, so no refusal of that save deletes it.
 */
internal fun CopyState.adding(changes: List<WaitingChange>): CopyState {
    val unknown = changes.filter { it.loginId !in logins }.mapTo(HashSet()) { it.id }
    val written = changes.mapTo(HashSet()) { it.ref }
    val before = waiting.map { it.copy(onRefusal = it.onRefusal.filterNot { delete -> delete.ref in written }) }
    val next = copy(waiting = before + changes)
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
