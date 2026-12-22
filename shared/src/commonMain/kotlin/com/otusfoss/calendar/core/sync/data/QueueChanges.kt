package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey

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

/**
 * [create] and what followed it up to the destroy that takes it back, when that destroy may go: none
 * of them is held, so nothing can be undone any more, and none waits for a change of another object.
 * Null when the server has to hear of them.
 */
internal fun List<WaitingChange>.takenBack(create: WaitingChange): Set<String>? {
    val same = filter { it.ref == create.ref }
    val end = same.indexOfFirst { it.action == ChangeAction.Destroy }
    if (end < 0) return null
    val chain = same.take(end + 1)
    val ids = chain.mapTo(HashSet()) { it.id }
    val others = mapTo(HashSet()) { it.id } - ids
    return ids.takeIf { chain.none { it.held || it.needs in others } }
}

/** With [changes] at the end of the queue. A login that was removed takes none. */
internal fun CopyState.adding(changes: List<WaitingChange>): CopyState {
    val unknown = changes.filter { it.loginId !in logins }.mapTo(HashSet()) { it.id }
    val next = copy(waiting = waiting + changes)
    return if (unknown.isEmpty()) next else next.refusing(unknown)
}

/** Without the changes [ids], which the server has or the user took back. */
internal fun CopyState.without(ids: Set<String>): CopyState = copy(waiting = waiting.filterNot { it.id in ids })

/**
 * Takes back the changes [ids] and those that depend on them, as refused. With no caller waiting
 * for any of them, [ids] are kept to be told; what depended on them needs no word of its own.
 */
internal fun CopyState.refusing(ids: Set<String>): CopyState {
    val gone = withDependents(ids)
    val told = gone.any { it in awaited }
    val news = if (told) emptyList() else waiting.filter { it.id in ids }
    return without(gone).copy(
        refused = refused + gone,
        unheard = unheard + news.associate { it.id to it.refusedAs() },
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
    return without(setOf(create.id)).copy(names = names + (account to mine))
}

/** Marks the create [id] as gone out, noting what its account already had, which it cannot be. */
internal fun CopyState.markingSent(id: String): CopyState =
    copy(waiting = waiting.map { if (it.id == id && !it.sent) markedSent(it) else it })

private fun CopyState.markedSent(change: WaitingChange): WaitingChange {
    val create = change.action as? ChangeAction.Create ?: return change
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
        rest.copy(waiting = rest.waiting.map { if (it.ref == create.ref) it.copy(target = serverId) else it })
    }

/** With [change] folded into the server's copy, for when the server took it but did not say how. */
internal fun CopyState.accepting(change: WaitingChange): CopyState {
    val only = copy(waiting = listOf(change))
    return copy(events = only.shownEvents(), calendars = only.shownCalendars())
}
