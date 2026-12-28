package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * Says what became of changes that already show on screen. A held change, such as a deletion,
 * shows with Undo and leaves the device once when its toast goes, by its timer or a swipe. Changes
 * of one kind count up in one toast, such as "2 events deleted", whose Undo takes all of them back.
 * A change the server refuses is taken back and named, also one refused [later], with nobody
 * waiting for it; that waits until the app is on screen.
 *
 * Every change runs in [work], on the main thread, which outlives pages and activities as the
 * toasts do, so a page can close at once. A toast only counts its time while it is drawn, so once
 * [shown] has been false for the Undo window, the held changes are sent and their toasts closed.
 */
class ChangeToasts(
    val toasts: ToastState,
    private val work: CoroutineScope,
    shown: StateFlow<Boolean>,
    later: Flow<List<RefusedChange>> = emptyFlow(),
) {
    /** The held changes each toast counts, by the toast's group. */
    private val counted = mutableMapOf<HeldKind, List<Held>>()

    /** Every held change that was neither sent nor taken back, also one whose toast is on its way out. */
    private val waiting = mutableSetOf<Held>()

    /** How many refusals each refusal toast counts. */
    private val refused = mutableMapOf<Refusal, Int>()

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
        work.launch {
            shown.collectLatest { visible ->
                if (visible) later.collect { news -> news.forEach { refuse(it.refusal) } }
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
     * and shows [refusal] when the server refuses it, or [success] once the server has it. A change
     * that waits for the network is silent.
     */
    fun submit(
        refusal: Refusal,
        success: String? = null,
        change: suspend () -> ChangeResult,
    ) {
        work.launch {
            val result = change()
            report(result, refusal)
            if (result == ChangeResult.Saved && success != null) toasts.show(ToastMessage(success))
        }
    }

    private fun offer(
        kind: HeldKind,
        hold: suspend () -> HeldChange,
    ) {
        work.launch {
            val change = hold()
            // A change that could not be made has nothing to undo, so it is named right away.
            if (change === ImpossibleChange) refuse(kind.refusal) else show(Held(kind, change))
        }
    }

    private fun show(change: Held) {
        val kind = change.kind
        // A toast that replaces another of its group never runs the old one's close, so it takes over its changes.
        val batch = counted[kind].takeIf { toasts.isShowing(kind) }.orEmpty() + change
        counted[kind] = batch
        waiting += change
        val undo = UiAction("Undo") { batch.forEach { held -> held.settle { it.undo() } } }
        toasts.show(
            ToastMessage(
                kind.text(batch.size),
                undo,
                group = kind,
                onClose = { batch.forEach(::send) },
                durationMillis = UNDO_WINDOW.inWholeMilliseconds,
            ),
        )
        heldCount.update { it + 1 }
    }

    private fun send(change: Held) = change.settle { report(it.send(), change.kind.refusal) }

    private fun sendAll() {
        counted.keys.forEach(toasts::dismiss)
        counted.clear()
        waiting.toList().forEach(::send)
    }

    private fun report(
        result: ChangeResult,
        refusal: Refusal,
    ) {
        if (result == ChangeResult.Refused) refuse(refusal)
    }

    /** Refusals of one kind count up in one toast. */
    private fun refuse(refusal: Refusal) {
        val count = 1 + (refused[refusal]?.takeIf { toasts.isShowing(refusal) } ?: 0)
        refused[refusal] = count
        toasts.show(ToastMessage(refusal.text(count), group = refusal))
    }

    /** A change that is settled once, by Undo or by leaving the device, whichever comes first. */
    private inner class Held(
        val kind: HeldKind,
        private val change: HeldChange,
    ) {
        fun settle(step: suspend (HeldChange) -> Unit) {
            if (waiting.remove(this)) work.launch { step(change) }
        }
    }
}

/** How long a held change can be taken back, as long as a toast with an action stays. */
private val UNDO_WINDOW = 6.seconds
