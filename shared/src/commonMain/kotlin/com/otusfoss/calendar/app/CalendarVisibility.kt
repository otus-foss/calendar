package com.otusfoss.calendar.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration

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

/** Runs [check] each time Calendar comes on screen and then every [interval] while it stays there. */
internal suspend fun checkWhileShown(
    shown: StateFlow<Boolean>,
    interval: Duration,
    check: suspend () -> Unit,
) {
    shown.collectLatest { visible ->
        while (visible) {
            check()
            delay(interval)
        }
    }
}
