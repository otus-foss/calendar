package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange

/**
 * Saves changes to the queue, which shows them at once, and sends them. A change is saved before it
 * shows, so it survives the app closing right after.
 */
internal class ChangeQueue(
    private val copy: DeviceCopy,
    private val sender: ChangeSender,
) {
    /** Queues what [make] returns for the state it is given, and sends it. */
    suspend fun save(make: (CopyState) -> List<WaitingChange>): ChangeResult = send(add(make))

    /** Queues what [make] returns, held back until the user can no longer undo it. */
    suspend fun hold(make: (CopyState) -> List<WaitingChange>): HeldChange = Held(add(make))

    /** Sends everything that may go. True when some still wait for the network or the server. */
    suspend fun sendWaiting(): Boolean = sender.send().retry

    private suspend fun add(make: (CopyState) -> List<WaitingChange>): List<WaitingChange> {
        var added = emptyList<WaitingChange>()
        copy.update { state ->
            added = make(state)
            state.adding(added)
        }
        return added
    }

    private suspend fun send(changes: List<WaitingChange>): ChangeResult {
        sender.send(changes.mapTo(HashSet()) { it.loginId })
        return copy.read().resultOf(changes.map { it.id })
    }

    private inner class Held(
        private val changes: List<WaitingChange>,
    ) : HeldChange {
        private val ids = changes.mapTo(HashSet()) { it.id }

        /** Takes back what is still held, with what was added on top of it. */
        override suspend fun undo() {
            copy.update { state ->
                val held = state.waiting.filter { it.id in ids && it.held }.mapTo(HashSet()) { it.id }
                state.without(state.withDependents(held))
            }
        }

        override suspend fun send(): ChangeResult {
            copy.update { state ->
                state.copy(waiting = state.waiting.map { if (it.id in ids) it.copy(held = false) else it })
            }
            return send(changes)
        }
    }
}
