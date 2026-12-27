package com.otusfoss.calendar.core.sync.domain

import kotlinx.coroutines.flow.StateFlow

/** Keeps the device's copy of every login's calendars and events in step with its server. */
interface CalendarSync {
    val status: StateFlow<SyncStatus>

    /** Sends the changes that wait, then fetches what changed. Returns when every login is done. */
    suspend fun refresh()
}

/** How the last sync went. */
data class SyncStatus(
    val running: Boolean = false,
    /** Whether a sync has finished since the first login was added, so an empty calendar is really empty. */
    val loaded: Boolean = false,
    val problem: SyncProblem? = null,
    /** The logins the last sync could not reach or read. */
    val failed: Set<String> = emptySet(),
    /** Whether there is a login to sync. One that could not be read counts. */
    val connected: Boolean = true,
    /** Whether every login has synced once, so nothing is missing for want of a first sync. */
    val complete: Boolean = loaded,
)

/** Why the device's copy may be behind. */
enum class SyncProblem {
    /** No server could be reached. */
    Offline,

    /** A server no longer accepts a saved login. */
    SignIn,

    /** A server answered with an error. */
    Server,

    /** The saved accounts could not be read from the device. */
    Accounts,
}
