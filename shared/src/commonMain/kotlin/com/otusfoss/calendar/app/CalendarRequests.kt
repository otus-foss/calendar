package com.otusfoss.calendar.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.events.domain.OccurrenceKey

/** What the platform asks Calendar to open from outside it, such as a tapped reminder. */
class CalendarRequests {
    internal var event: OccurrenceKey? by mutableStateOf(null)
        private set

    /** Shows the event of [key], over the Schedule. */
    fun openEvent(key: OccurrenceKey) {
        event = key
    }

    internal fun opened() {
        event = null
    }
}
