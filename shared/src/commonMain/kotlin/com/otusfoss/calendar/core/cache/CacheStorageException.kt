package com.otusfoss.calendar.core.cache

/**
 * The device could not read or save its copy. Cancellation and code errors are not storage
 * failures. A [transient] failure, such as a lock another connection holds, fails only this
 * operation and leaves the disk cache in use.
 */
class CacheStorageException(
    cause: Throwable,
    val transient: Boolean = false,
) : Exception("Calendar cache is unavailable", cause)

internal expect fun <T> cacheStorage(block: () -> T): T
