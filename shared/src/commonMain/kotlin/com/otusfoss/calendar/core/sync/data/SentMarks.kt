package com.otusfoss.calendar.core.sync.data

/**
 * Marks the change [id] as gone out. A create notes what its account already had, on the device and
 * as just [seen] at the server, which it cannot be.
 */
internal fun CopyState.markingSent(
    id: String,
    seen: Set<String> = emptySet(),
): CopyState =
    copy(
        waiting =
            waiting.map {
                when {
                    it.id != id -> it
                    it.sent -> it.knowing(seen)
                    else -> markedSent(it).knowing(seen)
                }
            },
    )

private fun WaitingChange.knowing(ids: Set<String>): WaitingChange {
    val create = action as? ChangeAction.Create
    return if (create == null || ids.isEmpty()) this else copy(action = create.copy(knownIds = create.knownIds + ids))
}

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
