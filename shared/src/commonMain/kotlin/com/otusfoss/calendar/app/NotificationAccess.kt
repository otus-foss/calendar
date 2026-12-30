package com.otusfoss.calendar.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The permission to show reminders: what the platform reports of it, and when the app wants it asked. */
class NotificationAccess {
    private val denied = MutableStateFlow(false)
    private val asking = MutableStateFlow(false)

    /** Whether the device keeps reminders from showing; false until the platform reports. */
    val off: StateFlow<Boolean> = denied.asStateFlow()

    /** Set while the app wants the platform to ask for the permission. */
    val wanted: StateFlow<Boolean> = asking.asStateFlow()

    fun report(allowed: Boolean) {
        denied.value = !allowed
    }

    fun ask() {
        asking.value = true
    }

    fun asked() {
        asking.value = false
    }
}
