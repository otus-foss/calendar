package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Settings in memory. */
class FakeSettingsRepository(
    settings: CalendarSettings = CalendarSettings(),
) : SettingsRepository {
    override val settings = MutableStateFlow(settings)

    override fun change(edit: (CalendarSettings) -> CalendarSettings) = settings.update(edit)
}
