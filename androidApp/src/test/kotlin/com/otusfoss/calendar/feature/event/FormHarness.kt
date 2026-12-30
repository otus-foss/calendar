package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.event.presentation.EventFormExits
import com.otusfoss.calendar.feature.event.presentation.EventFormSources
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDateTime

/** A form over fakes, which records how it was left. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FormHarness(
    key: OccurrenceKey? = null,
    start: LocalDateTime? = null,
    val events: FakeEventRepository = FakeEventRepository(),
    val calendars: FakeCalendarRepository = FakeCalendarRepository(),
    val settings: FakeSettingsRepository = FakeSettingsRepository(),
    clock: DeviceClock = SampleCalendars.clock,
    account: AccountKey? = null,
    restored: List<String> = emptyList(),
) {
    var left = 0
    val saves = mutableListOf<Pair<EventDraft, SeriesScope>>()
    var keptForm = emptyList<String>()

    val state =
        EventFormState(
            key,
            start,
            EventFormSources(events, calendars, settings, clock, account),
            TestScope(UnconfinedTestDispatcher()),
            EventFormExits(
                leave = { left++ },
                save = { draft, scope, form ->
                    saves += draft to scope
                    keptForm = form
                },
            ),
            restored,
        )

    val form get() = requireNotNull(state.form)
}
