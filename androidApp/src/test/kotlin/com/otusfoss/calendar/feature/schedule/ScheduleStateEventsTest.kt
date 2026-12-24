package com.otusfoss.calendar.feature.schedule

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleLoad
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which events show, how far they are loaded, and where a new one starts. */
class ScheduleStateEventsTest {
    @Test
    fun nothingShowsUntilTheDevicesCopyIsRead() =
        runTest {
            val schedule = ScheduleFixture(this, calendars = FakeCalendarRepository(accounts = null))

            assertEquals(ScheduleLoad.Reading, schedule.ui.load)
        }

    @Test
    fun withoutAnAccountNothingIsOnItsWay() =
        runTest {
            val schedule =
                ScheduleFixture(
                    this,
                    events = FakeEventRepository(emptyList()),
                    calendars = FakeCalendarRepository(accounts = emptyList()),
                    status = SyncStatus(connected = false),
                )

            assertEquals(ScheduleLoad.NoAccount, schedule.ui.load)
        }

    @Test
    fun theFirstSyncOfAnEmptyCopyLoads() =
        runTest {
            val schedule = ScheduleFixture(this, events = FakeEventRepository(emptyList()), status = SyncStatus(true))

            assertEquals(ScheduleLoad.Syncing, schedule.ui.load)
        }

    @Test
    fun aFailedFirstSyncSaysSo() =
        runTest {
            val offline = SyncStatus(problem = SyncProblem.Offline)
            val schedule = ScheduleFixture(this, events = FakeEventRepository(emptyList()), status = offline)

            assertEquals(ScheduleLoad.Failed, schedule.ui.load)
        }

    @Test
    fun whatTheDeviceHasStaysUsableOffline() =
        runTest {
            val schedule = ScheduleFixture(this, status = SyncStatus(loaded = true, problem = SyncProblem.Offline))

            assertEquals(ScheduleLoad.Ready, schedule.ui.load)
            assertEquals(SyncProblem.Offline, schedule.ui.problem)
        }

    @Test
    fun aDayWithoutEventsIsEmptyAfterItsLastOneIsDeleted() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(october(24))

            schedule.events.delete(SampleEvents.opening.key, SeriesScope.All)

            assertEquals(emptyList<String>(), schedule.titles(october(24)))
            assertEquals(ScheduleLoad.Ready, schedule.ui.load)
        }

    @Test
    fun onlyTheChosenAccountsEventsShow() =
        runTest {
            val schedule = ScheduleFixture(this)

            schedule.account = SampleCalendars.home

            assertEquals(listOf("Coffee with Eli", "Lunch with Nina"), schedule.titles(october(14)))
        }

    @Test
    fun aCalendarHiddenWhileItsDayShowsLosesItsEventsAndDot() =
        runTest {
            val schedule = ScheduleFixture(this)

            // The repository leaves a hidden calendar's events out and emits again.
            val gallery = SampleCalendars.gallery.key
            schedule.calendars.setShown(gallery, shown = false)
            schedule.events.events.value =
                schedule.events.events.value
                    .filter { it.calendar != gallery }

            assertEquals(
                2,
                schedule.ui.days
                    .calendarsOn(october(14))
                    .size,
            )
            assertEquals(6, schedule.titles(october(14))?.size)
        }

    @Test
    fun aDayHasOneDotPerCalendarInTheOrderOfItsEvents() =
        runTest {
            val schedule = ScheduleFixture(this)

            val calendars =
                schedule.ui.days
                    .calendarsOn(october(14))
                    .map { schedule.ui.calendarNames[it.calendar] }

            assertEquals(listOf("Personal", "Work", "Gallery"), calendars)
        }

    @Test
    fun declinedEventsLeaveTheScheduleWhileTheirSwitchIsOff() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.events.events.value = SampleEvents.reviewDeclined
            val declined = SampleEvents.posterReview.title
            assertEquals(true, schedule.titles(october(14))?.contains(declined))

            schedule.settings.change { it.copy(showsDeclined = false) }

            assertEquals(false, schedule.titles(october(14))?.contains(declined))
        }

    @Test
    fun aDeclinedEventGivesItsDayNoDot() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.events.events.value = SampleEvents.all.map { it.copy(declined = true) }

            assertTrue(
                schedule.ui.days
                    .calendarsOn(october(14))
                    .isEmpty(),
            )
        }

    @Test
    fun upcomingDropsWhatEndedAndKeepsTomorrow() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.Month)

            val upcoming =
                schedule.ui.upcoming
                    .orEmpty()
                    .map { (day, events) -> day to events.map { it.title } }

            assertEquals(october(14) to listOf("Poster design review", "Call with the print shop"), upcoming[0])
            assertEquals(listOf("Print fair", "Studio standup", "Catalogue proofs"), upcoming[1].second)
        }

    @Test
    fun aDayTappedInTheMonthReplacesUpcomingAlsoToday() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.Month)

            schedule.state.pickInMonth(october(14))
            assertNull(schedule.ui.upcoming)

            schedule.state.showToday()
            assertEquals(2, schedule.ui.upcoming?.size)
        }

    @Test
    fun aNewEventStartsAtTheNextFullHourTodayAndAtNineOnAnotherDay() =
        runTest {
            val schedule = ScheduleFixture(this)
            assertEquals(LocalDateTime(2026, 10, 14, 14, 0), schedule.state.newEventStart())

            schedule.state.select(october(17))

            assertEquals(LocalDateTime(2026, 10, 17, 9, 0), schedule.state.newEventStart())
        }

    @Test
    fun aNewEventLateInTheEveningStaysOnTheSelectedDay() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.clock.set(LocalDateTime(2026, 10, 14, 23, 10))

            assertEquals(LocalDateTime(2026, 10, 14, 23, 30), schedule.state.newEventStart())
        }

    @Test
    fun spreadingAndPinchingStepThroughMonthThreeDaysAndDay() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.Month)

            val spread = List(3) { schedule.state.spread().let { schedule.ui.view } }
            val pinched = List(3) { schedule.state.pinch().let { schedule.ui.view } }

            assertEquals(listOf(ScheduleView.ThreeDays, ScheduleView.Day, ScheduleView.Day), spread)
            assertEquals(listOf(ScheduleView.ThreeDays, ScheduleView.Month, ScheduleView.Month), pinched)
        }

    @Test
    fun agendaTakesNoPartInPinching() =
        runTest {
            val schedule = ScheduleFixture(this)

            schedule.state.spread()
            schedule.state.pinch()

            assertEquals(ScheduleView.Agenda, schedule.ui.view)
        }
}
