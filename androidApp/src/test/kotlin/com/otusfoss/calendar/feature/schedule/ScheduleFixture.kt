package com.otusfoss.calendar.feature.schedule

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSelection
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSources
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleState
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Instant

/** A device clock a test can move, and whose zone it can change. It starts at the designs' moment. */
internal class MovingClock : Clock {
    var zone = TimeZone.of("Europe/Zurich")
    private var time = SampleCalendars.now.toInstant(zone)

    val device = DeviceClock(this) { zone }

    fun set(local: LocalDateTime) {
        time = local.toInstant(zone)
    }

    override fun now(): Instant = time
}

/** A Schedule over the sample data, whose collections run as soon as something changes. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ScheduleFixture(
    test: TestScope,
    view: ScheduleView = ScheduleView.Agenda,
    val events: FakeEventRepository = FakeEventRepository(),
    val calendars: FakeCalendarRepository = FakeCalendarRepository(),
    status: SyncStatus = SyncStatus(loaded = true),
    weekStart: DayOfWeek = DayOfWeek.MONDAY,
    start: ScheduleSelection = ScheduleSelection(),
) {
    val clock = MovingClock()
    val settings = FakeSettingsRepository(CalendarSettings(view))
    val sync = FakeCalendarSync(status)
    var account: AccountKey? = null
    val scope =
        kotlinx.coroutines.CoroutineScope(
            test.backgroundScope.coroutineContext + UnconfinedTestDispatcher(test.testScheduler),
        )
    val state =
        ScheduleState(ScheduleSources(events, calendars, settings, sync), clock.device, scope, weekStart, start) {
            account
        }

    val ui get() = state.ui

    /** The titles the state lists on [day]. */
    fun titles(day: LocalDate): List<String>? = ui.days.on(day)?.map { it.title }
}

internal fun october(day: Int) = LocalDate(2026, 10, day)
