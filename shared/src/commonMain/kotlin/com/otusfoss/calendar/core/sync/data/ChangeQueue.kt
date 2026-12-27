package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Saves changes to the queue, which shows them at once, and sends them. A change is saved before it
 * shows, so it survives the app closing right after. One the device could not save counts as refused.
 */
internal class ChangeQueue(
    private val copy: DeviceCopy,
    private val sender: ChangeSender,
) {
    /** Queues what [make] returns for the state it is given, and sends it. */
    suspend fun save(make: (CopyState) -> List<WaitingChange>): ChangeResult = send(add(make))

    /** Queues what [make] returns, held back until the user can no longer undo it. */
    suspend fun hold(make: (CopyState) -> List<WaitingChange>): HeldChange {
        val added = add(make)
        // What the device could not save never shows, so there is nothing to take back.
        val unsaved = copy.state.value.resultOf(added.map { it.id }) == ChangeResult.Refused
        return if (unsaved) ImpossibleChange else Held(added)
    }

    /**
     * Sends everything that may go. True when some still wait for the network or the server, which
     * the caller tries again itself.
     */
    suspend fun sendWaiting(): Boolean = sender.send(run = SendRun(asksAgain = false)).retry

    private suspend fun add(make: (CopyState) -> List<WaitingChange>): List<WaitingChange> {
        var added = emptyList<WaitingChange>()
        copy.update(unstored = { it.turningDown(added) }) { state ->
            added = make(state)
            // Whoever gets these back hears what becomes of them.
            state.copy(awaited = state.awaited + added.map { it.id }).adding(added)
        }
        return added
    }

    private suspend fun send(changes: List<WaitingChange>): ChangeResult {
        val ids = changes.mapTo(HashSet()) { it.id }
        var failed = true
        try {
            sender.send(changes.mapTo(HashSet()) { it.loginId })
            failed = false
            return release(ids).resultOf(ids)
        } finally {
            // The caller gets no result, so a later refusal is news again.
            if (failed) withContext(NonCancellable) { release(ids) }
        }
    }

    /** From here on a refusal of [ids] is told by [DeviceCopy.unheard]. */
    private suspend fun release(ids: Set<String>): CopyState = copy.update { it.copy(awaited = it.awaited - ids) }

    private inner class Held(
        private val changes: List<WaitingChange>,
    ) : HeldChange {
        private val ids = changes.mapTo(HashSet()) { it.id }

        /** Takes back what is still held, with what cannot stand without it. */
        override suspend fun undo() {
            copy.update { state ->
                val held = state.waiting.filter { it.id in ids && it.held }.mapTo(HashSet()) { it.id }
                // A change made of the series as the held one had ended it cannot stand, which is told.
                val told = state.refusing(state.carryingCut(held))
                told.takingBack(told.withDependents(held)).copy(awaited = told.awaited - ids)
            }
            // What waited behind the held change may go now.
            sender.send(changes.mapTo(HashSet()) { it.loginId })
        }

        override suspend fun send(): ChangeResult {
            copy.update { state ->
                state.copy(waiting = state.waiting.map { if (it.id in ids) it.copy(held = false) else it })
            }
            return send(changes)
        }
    }
}
