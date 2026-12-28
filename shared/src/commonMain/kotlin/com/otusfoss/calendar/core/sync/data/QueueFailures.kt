package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.JmapException

/**
 * How the change queue treats a [JmapException]. It is Mail's reading, except that a read-only
 * account refuses the change: a login has several accounts, and one that only reads must not stop
 * the changes of the others.
 * - [RetryLater]: no connection or a server that asks to be tried later. The change waits.
 * - [WaitForUser]: a rejected sign-in or forbidden access. The change waits.
 * - [Refused]: the server rejected this change or request. It is dropped.
 * - [Unclear]: the server answered with an unclear failure. The change is passed over, and dropped
 *   after [QUEUE_MAX_TRIES] tries counted only while the server takes other requests.
 */
internal enum class QueueFailure { RetryLater, WaitForUser, Refused, Unclear }

/**
 * Classifies [this] for the change queue. Only a missing connection, a sign-in or account block, or
 * a server that asks to be tried later keeps the queue waiting. A method error or client request
 * error refuses the call. Anything else is unclear.
 */
internal fun JmapException.queueFailure(): QueueFailure =
    when (this) {
        is JmapException.MethodError -> methodQueueFailure(type)

        is JmapException.RequestFailed -> requestQueueFailure()

        is JmapException.UploadTooLarge, is JmapException.Unsupported -> QueueFailure.Refused

        // A page that is not JMAP comes from a gateway or a captive portal, not from the change.
        is JmapException.NotJmap, is JmapException.Unreachable -> QueueFailure.RetryLater

        is JmapException.ResponseTooLarge -> QueueFailure.Unclear

        else -> QueueFailure.WaitForUser
    }

/** Whether a `SetError` of this type asks for the change again later instead of refusing it. */
internal fun isTemporarySetError(type: String): Boolean = type == "rateLimit"

private fun methodQueueFailure(type: String): QueueFailure =
    when (type) {
        // With `stateMismatch`, others changed the account since the change was compared with it.
        "serverUnavailable", "stateMismatch" -> QueueFailure.RetryLater

        "serverFail", "serverPartialFail" -> QueueFailure.Unclear

        else -> QueueFailure.Refused
    }

private fun JmapException.RequestFailed.requestQueueFailure(): QueueFailure {
    // Too many requests at once says nothing about the change, only to send it again later.
    if (limit == "maxConcurrentRequests") return QueueFailure.RetryLater
    return when (status) {
        UNAUTHORIZED, FORBIDDEN -> QueueFailure.WaitForUser
        REQUEST_TIMEOUT, TOO_MANY_REQUESTS -> QueueFailure.RetryLater
        in BAD_GATEWAY..GATEWAY_TIMEOUT -> QueueFailure.RetryLater
        in BAD_REQUEST..LAST_CLIENT_ERROR -> QueueFailure.Refused
        else -> QueueFailure.Unclear
    }
}

/** How often each change failed without a clear answer since the app started. Copied from Mail. */
internal class QueueTries(
    private val maxTries: Int = QUEUE_MAX_TRIES,
) {
    private var counts = emptyMap<String, Int>()

    /** Records one unclear failure for [key] and returns true once it has reached [maxTries]. */
    fun reachedLimit(key: String): Boolean {
        val count = (counts[key] ?: 0) + 1
        counts = counts + (key to count)
        return count >= maxTries
    }

    /** Forgets the keys that are not in [waiting], since what left the queue is not tried again. */
    fun keep(waiting: Set<String>) {
        counts = counts.filterKeys { it in waiting }
    }
}

/** How often a change may fail without a clear answer before the queue drops it. */
internal const val QUEUE_MAX_TRIES = 3

/** How many changes of a login in a row may fail without a clear answer before its run stops. */
internal const val QUEUE_MAX_UNCLEAR = 2

private const val BAD_REQUEST = 400
private const val UNAUTHORIZED = 401
private const val FORBIDDEN = 403
private const val REQUEST_TIMEOUT = 408
private const val TOO_MANY_REQUESTS = 429
private const val LAST_CLIENT_ERROR = 499
private const val BAD_GATEWAY = 502
private const val GATEWAY_TIMEOUT = 504
