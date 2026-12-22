package com.otusfoss.calendar.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether Calendar is on screen, as the platform reports it; until it reports, Calendar counts as shown. */
class CalendarVisibility {
    private val visible = MutableStateFlow(true)

    internal val shown: StateFlow<Boolean> = visible.asStateFlow()

    /** Calendar came on screen, as when its activity started. */
    fun show() {
        visible.value = true
    }

    /** Calendar left the screen, as when its activity stopped. */
    fun hide() {
        visible.value = false
    }
}
