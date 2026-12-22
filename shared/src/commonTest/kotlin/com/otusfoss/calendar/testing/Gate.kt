package com.otusfoss.calendar.testing

import kotlinx.coroutines.CompletableDeferred

/** Holds the first request with [method] until [open], so a test can act while it is under way. */
class Gate(
    server: FakeCalendarServer,
    method: String,
) {
    private val reached = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()

    init {
        server.beforeAnswer = { names ->
            if (method in names && reached.complete(Unit)) release.await()
        }
    }

    suspend fun awaitRequest() = reached.await()

    fun open() {
        release.complete(Unit)
    }
}
