package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * Says what became of changes that already show on screen. A held change, such as a deletion,
 * shows with Undo and leaves the device once when its toast goes, by its timer or a swipe. Changes
 * of one kind count up in one toast, such as "2 events deleted", whose Undo takes all of them back.
 * A change the server refuses is taken back and named.
 *
 * Every change runs in [work], on the main thread, which outlives pages and activities as the
 * toasts do, so a page can close at once. A toast only counts its time while it is drawn, so once
 * [shown] has been false for the Undo window, the held changes are sent and their toasts closed.
 */
class ChangeToasts(
    val toasts: ToastState,
    private val work: CoroutineScope,
    shown: StateFlow<Boolean>,
) {
    /** The held changes each toast counts, by the toast's group. */
    private val batches = mutableMapOf<HeldKind, List<Held>>()

    /** How many changes were held so far, so one that arrives off screen gets an Undo window of its own. */
    private val heldCount = MutableStateFlow(0)

    init {
        work.launch {
            combine(shown, heldCount) { visible, _ -> visible }.collectLatest { visible ->
                if (visible) return@collectLatest
                delay(UNDO_WINDOW)
                sendAll()
            }
        }
    }

    /** Runs [delete] and says "Event deleted" with Undo. */
    fun deleted(delete: suspend () -> HeldChange) = offer(HeldKind.Deleted, delete)

    /** Runs [hold], which gives [answer] to an invitation, and says so with Undo. */
    fun answered(
        answer: Answer,
        hold: suspend () -> HeldChange,
    ) = offer(answer.heldKind, hold)

    /**
     * Runs a [change] that has no Undo, such as a save or the confirmed deletion of a whole series,
     * and shows [refusal] when the server refuses it. A change that waits for the network is silent.
     */
    fun submit(
        refusal: Refusal,
        change: suspend () -> ChangeResult,
    ) {
        work.launch { report(change(), refusal) }
    }

    private fun offer(
        kind: HeldKind,
        hold: suspend () -> HeldChange,
    ) {
        work.launch { show(kind, Held(hold())) }
    }

    private fun show(
        kind: HeldKind,
        change: Held,
    ) {
        // A toast that replaces another of its group never runs the old one's close, so it takes over its changes.
        val batch = batches[kind].takeIf { toasts.isShowing(kind) }.orEmpty() + change
        batches[kind] = batch
        val undo = UiAction("Undo") { batch.forEach { held -> held.settle { it.undo() } } }
        toasts.show(
            ToastMessage(
                kind.text(batch.size),
                undo,
                group = kind,
                onClose = { send(kind, batch) },
                durationMillis = UNDO_WINDOW.inWholeMilliseconds,
            ),
        )
        heldCount.update { it + 1 }
    }

    private fun send(
        kind: HeldKind,
        batch: List<Held>,
    ) = batch.forEach { held -> held.settle { report(it.send(), kind.refusal) } }

    private fun sendAll() {
        batches.forEach { (kind, batch) ->
            toasts.dismiss(kind)
            send(kind, batch)
        }
        batches.clear()
    }

    private fun report(
        result: ChangeResult,
        refusal: Refusal,
    ) {
        if (result == ChangeResult.Refused) toasts.show(ToastMessage(refusal.text, group = refusal))
    }

    /** A change that is settled once, by Undo or by leaving the device, whichever comes first. */
    private inner class Held(
        private val change: HeldChange,
    ) {
        private var settled = false

        fun settle(step: suspend (HeldChange) -> Unit) {
            if (settled) return
            settled = true
            work.launch { step(change) }
        }
    }
}

/** How long a held change can be taken back, as long as a toast with an action stays. */
private val UNDO_WINDOW = 6.seconds
