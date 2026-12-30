package com.otusfoss.calendar.feature.settings.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.settings.domain.DefaultCalendarPick
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.core.sync.presentation.Refusal
import kotlin.time.Duration

/** What Settings changes. Each change shows at once. */
class SettingsState(
    private val settings: SettingsRepository,
    private val defaultCalendar: DefaultCalendarPick,
    private val changes: ChangeToasts,
) {
    /** Puts new events into [calendar]. A change the server refuses is taken back and named. */
    fun makeDefault(calendar: CalendarKey) =
        changes.submit(Refusal.SaveCalendar, change = defaultCalendar.pick(calendar))

    /** Starts new events with the first of [reminders], or with none. */
    fun setReminder(reminders: List<Duration>) = settings.change { it.copy(reminder = reminders.firstOrNull()) }

    /** Lists declined events in the Schedule, or leaves them out. */
    fun showDeclined(shows: Boolean) = settings.change { it.copy(showsDeclined = shows) }
}
