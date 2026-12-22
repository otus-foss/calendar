package com.otusfoss.calendar.feature.settings.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal
import kotlin.time.Duration

/** What Settings changes. Each change shows at once. */
class SettingsState(
    private val settings: SettingsRepository,
    private val calendars: CalendarRepository,
    private val changes: ChangeToasts,
) {
    /**
     * Puts new events into [calendar]: on this device, and on its server as its account's default. A
     * refused change is taken back on the device too, unless the user has picked another since.
     */
    fun makeDefault(calendar: CalendarKey) {
        val previous = settings.settings.value.defaultCalendar
        settings.change { it.copy(defaultCalendar = calendar) }
        changes.submit(Refusal.SaveCalendar) {
            val result = calendars.makeDefault(calendar)
            if (result == ChangeResult.Refused) takeBack(calendar, previous)
            result
        }
    }

    /** Starts new events with the first of [reminders], or with none. */
    fun setReminder(reminders: List<Duration>) = settings.change { it.copy(reminder = reminders.firstOrNull()) }

    private fun takeBack(
        refused: CalendarKey,
        previous: CalendarKey?,
    ) = settings.change { if (it.defaultCalendar == refused) it.copy(defaultCalendar = previous) else it }
}
