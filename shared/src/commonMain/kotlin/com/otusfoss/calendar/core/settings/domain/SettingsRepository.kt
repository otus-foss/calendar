package com.otusfoss.calendar.core.settings.domain

import kotlinx.coroutines.flow.StateFlow

/** The [CalendarSettings] of this device, which last until the user changes them. */
interface SettingsRepository {
    val settings: StateFlow<CalendarSettings>

    /** Saves what [edit] makes of the current settings. It shows in [settings] at once. */
    fun change(edit: (CalendarSettings) -> CalendarSettings)
}
