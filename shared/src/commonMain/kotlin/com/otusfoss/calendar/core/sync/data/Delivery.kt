package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.SetError

/** What became of one change that was sent. */
internal sealed interface Delivery {
    /**
     * The server answered. [cache] and [copy] record what it has now, which replaces the change.
     * [cache] gets the copy as it was before.
     */
    class Answered(
        val accepted: Boolean,
        val cache: CacheWrite.(CopyState) -> Unit = {},
        val copy: CopyState.() -> CopyState = { this },
    ) : Delivery

    /**
     * The server is out of reach or asks for it later; the change waits and is tried again. [problem]
     * is what the user is told, and null when nothing is wrong with the server.
     */
    class Later(
        val problem: SyncProblem? = SyncProblem.Server,
    ) : Delivery

    /** The change waits for the user, such as for a new password, which [problem] tells them. */
    class Blocked(
        val problem: SyncProblem,
    ) : Delivery

    /**
     * What the change depends on, or what became of it, could not be read. It waits, however often
     * that happens, and the login's other changes go on.
     */
    data object Unread : Delivery

    /** The server failed without saying why. */
    data object Unclear : Delivery
}

internal fun accepted(
    cache: CacheWrite.(CopyState) -> Unit = {},
    copy: CopyState.() -> CopyState,
): Delivery = Delivery.Answered(true, cache, copy)

internal fun refused(): Delivery = Delivery.Answered(false)

/** Refuses [change] of an account that is out of reach for good, where nobody can say what it did. */
internal fun outOfReach(change: WaitingChange): Delivery = Delivery.Answered(false, copy = { keepingMade(change.id) })

internal fun refused(error: SetError): Delivery = if (isTemporarySetError(error.type)) Delivery.Later() else refused()

/** What a failed request means for the change that was in it. */
internal fun JmapException.delivery(): Delivery =
    when (queueFailure()) {
        // Others changed the account in between, so the next run sends it again.
        QueueFailure.RetryLater -> Delivery.Later(problem().takeUnless { isStateMismatch })

        QueueFailure.WaitForUser -> Delivery.Blocked(problem())

        QueueFailure.Refused -> refused()

        QueueFailure.Unclear -> Delivery.Unclear
    }

private val JmapException.isStateMismatch: Boolean
    get() = this is JmapException.MethodError && type == "stateMismatch"

/** What [read] gives, or null when that part of the answer failed after the change was made. */
internal inline fun <T> readBack(read: () -> T): T? =
    try {
        read()
    } catch (expected: JmapException) {
        null
    }

/** The `SetError` for an object the server does not have. */
internal const val NOT_FOUND = "notFound"
