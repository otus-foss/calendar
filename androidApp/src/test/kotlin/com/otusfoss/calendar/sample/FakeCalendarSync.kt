package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow

/** A sync that is done, unless [status] says otherwise, and counts how often it was asked to [refresh]. */
class FakeCalendarSync(
    status: SyncStatus = SyncStatus(loaded = true),
) : CalendarSync {
    override val status = MutableStateFlow(status)
    var refreshes = 0
        private set

    override suspend fun refresh() {
        refreshes++
    }
}
