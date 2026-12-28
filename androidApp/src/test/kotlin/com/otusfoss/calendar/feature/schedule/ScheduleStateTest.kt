package com.otusfoss.calendar.feature.schedule

import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.presentation.ScheduleSelection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** The selected day, the shown month, and the date they are measured against. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleStateTest {
    @Test
    fun itOpensOnTodayInTheRememberedView() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.ThreeDays)

            assertEquals(ScheduleView.ThreeDays, schedule.ui.view)
            assertEquals(october(14), schedule.ui.selected)
            assertEquals(listOf(october(14), october(15), october(16)), schedule.ui.shownDays())
            assertNotNull(schedule.titles(october(14)))
        }

    @Test
    fun theViewIsSavedOnTheDeviceAndKeepsTheDay() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(october(17))

            schedule.state.open(ScheduleView.Month)

            assertEquals(ScheduleView.Month, schedule.settings.settings.value.view)
            assertEquals(october(17), schedule.ui.selected)
        }

    @Test
    fun aSelectionOnTodayFollowsTheDatePastMidnight() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.clock.set(LocalDateTime(2026, 10, 14, 23, 59))
            val visible = MutableStateFlow(true)
            schedule.scope.launch { schedule.state.keepTime(visible) }
            schedule.clock.set(LocalDateTime(2026, 10, 15, 0, 0))

            advanceTimeBy(1.minutes)
            runCurrent()

            assertEquals(october(15), schedule.ui.today)
            assertEquals(october(15), schedule.ui.selected)
        }

    @Test
    fun aDaySelectedAheadFollowsTheDateOnceItIsToday() =
        runTest {
            val schedule = ScheduleFixture(this)
            val visible = MutableStateFlow(true)
            schedule.scope.launch { schedule.state.keepTime(visible) }
            schedule.state.select(october(15))

            schedule.clock.set(LocalDateTime(2026, 10, 15, 0, 0))
            advanceTimeBy(1.minutes)
            runCurrent()
            schedule.clock.set(LocalDateTime(2026, 10, 16, 0, 0))
            advanceTimeBy(1.minutes)
            runCurrent()

            assertEquals(october(16), schedule.ui.selected)
        }

    @Test
    fun aSelectedDayStaysWhenTheAppComesBackAnotherDay() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(october(20))
            val visible = MutableStateFlow(false)
            schedule.scope.launch { schedule.state.keepTime(visible) }
            schedule.clock.set(LocalDateTime(2026, 10, 16, 8, 0))

            visible.value = true

            assertEquals(october(16), schedule.ui.today)
            assertEquals(october(20), schedule.ui.selected)
        }

    @Test
    fun aDayPickedAheadThatPassedWhileTheAppWasAwayGivesWayToToday() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(october(15))
            val visible = MutableStateFlow(false)
            schedule.scope.launch { schedule.state.keepTime(visible) }
            schedule.clock.set(LocalDateTime(2026, 10, 16, 8, 0))

            visible.value = true

            assertEquals(october(16), schedule.ui.selected)
            val restored = ScheduleSelection(october(10), ahead = true)
            assertEquals(october(14), ScheduleFixture(this, start = restored).ui.selected)
        }

    @Test
    fun aZoneChangeMovesTodayWhenTheEventsEmitAgain() =
        runTest {
            val schedule = ScheduleFixture(this)

            // 13:40 in Zurich is already the next day on Kiritimati.
            schedule.clock.zone = TimeZone.of("Pacific/Kiritimati")
            schedule.events.events.value =
                schedule.events.events.value
                    .drop(1)

            assertEquals(october(15), schedule.ui.today)
        }

    @Test
    fun pagingMovesByOneDayAcrossAYear() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(LocalDate(2026, 12, 31))

            schedule.state.page(1)

            assertEquals(LocalDate(2027, 1, 1), schedule.ui.selected)
            assertEquals(YearMonth(2027, 1), schedule.ui.month)
        }

    @Test
    fun pagingMovesByThreeDaysAcrossAMonth() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.ThreeDays)
            schedule.state.select(october(31))

            schedule.state.page(1)
            assertEquals(LocalDate(2026, 11, 3), schedule.ui.selected)

            schedule.state.page(-1)
            assertEquals(october(31), schedule.ui.selected)
        }

    @Test
    fun pagingTheMonthViewKeepsTheSelectedDay() =
        runTest {
            val schedule = ScheduleFixture(this, ScheduleView.Month)

            schedule.state.page(3)

            assertEquals(YearMonth(2027, 1), schedule.ui.month)
            assertEquals(october(14), schedule.ui.selected)
            assertEquals(true, schedule.ui.awayFromToday)
        }

    @Test
    fun todayLeadsBackFromAnotherDayAndMonth() =
        runTest {
            val schedule = ScheduleFixture(this)
            schedule.state.select(october(20))
            schedule.state.show(YearMonth(2026, 12))

            schedule.state.showToday()

            assertEquals(october(14), schedule.ui.selected)
            assertEquals(YearMonth(2026, 10), schedule.ui.month)
            assertEquals(false, schedule.ui.awayFromToday)
        }

    @Test
    fun aWeekStartingOnSundayLoadsItsNeighborsFromSunday() =
        runTest {
            val schedule = ScheduleFixture(this, weekStart = DayOfWeek.SUNDAY)
            schedule.state.select(LocalDate(2027, 3, 3))
            schedule.state.show(YearMonth(2026, 10))

            // The week of Wednesday 3 March 2027 starts on Sunday 28 February; the one before on 21 February.
            assertNotNull(schedule.titles(LocalDate(2027, 2, 21)))
            assertNull(schedule.titles(LocalDate(2027, 2, 20)))
        }

    @Test
    fun aBrowsedMonthHasItsWholeGridAndItsNeighborsLoaded() =
        runTest {
            val schedule = ScheduleFixture(this)

            schedule.state.show(YearMonth(2027, 6))

            assertNotNull(schedule.titles(LocalDate(2027, 4, 26)))
            assertNotNull(schedule.titles(LocalDate(2027, 8, 1)))
            assertNull(schedule.titles(LocalDate(2027, 9, 1)))
        }

    @Test
    fun aRestoredSelectionIsKept() =
        runTest {
            val saved = ScheduleSelection(october(24), YearMonth(2026, 11), listsDay = true)

            val schedule = ScheduleFixture(this, ScheduleView.Month, start = saved)

            assertEquals(october(24), schedule.ui.selected)
            assertEquals(YearMonth(2026, 11), schedule.ui.month)
            assertNull(schedule.ui.upcoming)
        }
}
