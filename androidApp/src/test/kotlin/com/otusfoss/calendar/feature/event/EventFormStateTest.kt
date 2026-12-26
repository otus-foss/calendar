package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.event.presentation.EventForm
import com.otusfoss.calendar.feature.event.presentation.FormQuestion
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class EventFormStateTest {
    private val walkthrough = SampleEvents.walkthrough
    private val series = walkthrough.copy(repeats = true)

    /** A rule and reminders the app can show and keep but not make. */
    private val custom =
        EventDetails(
            series,
            repeat = Repeat.Custom(2, RepeatUnit.Week, times = 5),
            reminders = listOf(7.minutes, 90.minutes),
            people = listOf(Attendee(SamplePeople.ruby, me = true), Attendee(SamplePeople.nina)),
        )

    private fun edit(details: EventDetails = EventDetails(series, repeat = Repeat.Daily)) =
        FormHarness(
            key = series.key,
            events = FakeEventRepository(listOf(details.occurrence), mapOf(series.key to details)),
        )

    private fun clockAt(now: LocalDateTime) =
        DeviceClock(
            object : Clock {
                override fun now(): Instant = now.toInstant(TimeZone.UTC)
            },
        ) { TimeZone.UTC }

    @Test
    fun aFormOpenedAt2345StartsAtMidnight() {
        val harness = FormHarness(clock = clockAt(LocalDateTime(2026, 10, 14, 23, 45)))

        assertEquals(
            EventTime(LocalDateTime(2026, 10, 15, 0, 0), LocalDateTime(2026, 10, 15, 0, 30)),
            harness.form.time,
        )
    }

    @Test
    fun aNewEventStartsAtTheNextHourInTheDefaultCalendarWithTheDefaultReminder() {
        val harness = FormHarness()

        assertEquals(LocalDateTime(2026, 10, 14, 14, 0), harness.form.time.start)
        assertEquals(SampleCalendars.work.key, harness.form.calendar)
        assertEquals(listOf(15.minutes), harness.form.reminders)
    }

    @Test
    fun aNewEventGoesToTheAccountPickedInTheSidebar() {
        assertEquals(SampleCalendars.personal.key, FormHarness(account = SampleCalendars.home).form.calendar)
    }

    @Test
    fun withoutAWritableCalendarThereIsNothingToSaveTo() {
        val readOnly =
            SampleCalendars.accounts.map { account ->
                account.copy(calendars = account.calendars.map { it.copy(access = CalendarAccess()) })
            }
        val harness = FormHarness(calendars = FakeCalendarRepository(readOnly))

        assertNull(harness.form.calendar)
        assertFalse(harness.state.canSave)
        harness.state.save()
        assertEquals(0, harness.saves.size)
    }

    @Test
    fun aNewFormOpenedBeforeTheCalendarsTakesTheDefaultOnceTheyArrive() {
        val calendars = FakeCalendarRepository(emptyList())
        val harness = FormHarness(calendars = calendars)
        assertFalse(harness.state.canSave)

        calendars.accounts.value = SampleCalendars.accounts

        assertEquals(SampleCalendars.work.key, harness.form.calendar)
        assertTrue(harness.state.canSave)
        harness.state.back()
        assertEquals("Taking the default is not a change", 1, harness.left)
    }

    @Test
    fun aNewEventWhoseCalendarIsDeletedMovesToTheDefault() {
        val calendars = FakeCalendarRepository()
        val harness = FormHarness(calendars = calendars)
        harness.state.edit { copy(calendar = SampleCalendars.gallery.key) }

        calendars.accounts.value =
            SampleCalendars.accounts.map { account ->
                account.copy(calendars = account.calendars - SampleCalendars.gallery)
            }

        assertEquals(SampleCalendars.work.key, harness.form.calendar)
        assertTrue(harness.state.canSave)
    }

    @Test
    fun aNewEventWaitsForAnotherChoiceOnceItsAccountIsGone() {
        val calendars = FakeCalendarRepository()
        val harness = FormHarness(calendars = calendars, account = SampleCalendars.home)

        calendars.accounts.value = SampleCalendars.accounts.filterNot { it.key == SampleCalendars.home }

        assertEquals(SampleCalendars.personal.key, harness.form.calendar)
        assertFalse(harness.state.canSave)
        harness.state.edit { copy(calendar = SampleCalendars.work.key) }
        assertTrue(harness.state.canSave)
    }

    @Test
    fun aNewEventWaitsForThePickedAccountWhileItIsNotListed() {
        val others = SampleCalendars.accounts.filterNot { it.key == SampleCalendars.home }
        val calendars = FakeCalendarRepository(others)
        val harness = FormHarness(calendars = calendars, account = SampleCalendars.home)
        assertNull(harness.form.calendar)

        calendars.accounts.value = SampleCalendars.accounts

        assertEquals(SampleCalendars.personal.key, harness.form.calendar)
    }

    @Test
    fun anUnchangedEventClosesWithoutSaving() {
        val harness = edit()
        harness.state.save()

        assertEquals(1, harness.left)
        assertEquals(0, harness.saves.size)
    }

    @Test
    fun aChangedSeriesIsSavedForTheScopePicked() {
        SeriesScope.entries.forEach { scope ->
            val harness = edit()
            harness.state.edit { copy(title = "Second walkthrough") }
            harness.state.save()
            assertEquals(FormQuestion.Scope(onlyThis = true), harness.state.question)

            // The sheet closes itself before it says what was picked.
            harness.state.dismiss()
            harness.state.pickScope(scope)

            assertEquals(listOf(scope), harness.saves.map { it.second })
        }
    }

    @Test
    fun oneEventOfAWeeklySeriesCanMoveToAnotherDayInEveryScope() {
        val weekly = EventDetails(series, repeat = Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)))

        SeriesScope.entries.forEach { scope ->
            val harness = edit(weekly)
            harness.state.edit { movedTo(SampleEvents.day(15)) }
            harness.state.save()
            assertEquals(Repeat.Weekly(setOf(DayOfWeek.THURSDAY)), harness.form.repeat)
            assertEquals(FormQuestion.Scope(onlyThis = true), harness.state.question)
            harness.state.pickScope(scope)

            val (draft, picked) = harness.saves.single()
            assertEquals(scope, picked)
            assertEquals(SampleEvents.day(15), draft.time.start.date)
            assertEquals("The time alone moves the series", weekly.repeat, draft.repeat)
        }
    }

    @Test
    fun aWeekdayPassedThroughDoesNotStayInTheRule() {
        val both = Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val harness = edit(EventDetails(series, repeat = both))
        harness.state.edit { movedTo(SampleEvents.day(15)) }
        harness.state.edit { movedTo(SampleEvents.day(16)) }

        assertEquals(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)), harness.form.repeat)
        harness.state.edit { movedTo(SampleEvents.day(14)) }
        assertEquals(both, harness.form.repeat)
    }

    @Test
    fun aChangedRuleReminderOrCalendarIsNeverForOneEventAlone() {
        listOf<EventForm.() -> EventForm>(
            { copy(repeat = Repeat.Monthly) },
            { withReminders(listOf(5.minutes)) },
            { copy(calendar = SampleCalendars.work.key) },
        ).forEach { change ->
            val harness = edit()
            harness.state.edit(change)
            harness.state.save()

            assertEquals(FormQuestion.Scope(onlyThis = false), harness.state.question)
        }
    }

    @Test
    fun aReminderAloneNeverSplitsASeriesWithGuests() {
        val harness = edit(custom)
        harness.state.edit { withReminders(listOf(5.minutes)) }
        harness.state.save()
        assertEquals(FormQuestion.Scope(onlyThis = false, following = false), harness.state.question)

        harness.state.edit { copy(title = "Second walkthrough") }
        harness.state.save()
        assertEquals(FormQuestion.Scope(onlyThis = false), harness.state.question)
    }

    @Test
    fun aCustomRuleCustomRemindersAndThePeopleAreKept() {
        val harness = edit(custom)
        harness.state.edit { copy(title = "Second walkthrough ") }
        harness.state.save()
        harness.state.pickScope(SeriesScope.All)

        val draft = harness.saves.single().first
        assertEquals("Second walkthrough", draft.title)
        assertEquals(custom.repeat, draft.repeat)
        assertEquals(custom.reminders, draft.reminders)
        assertEquals(listOf(SamplePeople.nina), draft.people)
        assertEquals(walkthrough.time, draft.time)
    }

    @Test
    fun whatSyncChangesWhileEditingIsKeptInUntouchedFields() {
        val single = EventDetails(walkthrough)
        val events = FakeEventRepository(listOf(walkthrough))
        val harness = FormHarness(key = walkthrough.key, events = events)
        harness.state.edit { copy(title = "Second walkthrough") }
        events.events.value = listOf(single.occurrence.copy(place = "East Gallery"))
        harness.state.save()

        val draft = harness.saves.single().first
        assertEquals("East Gallery", draft.place)
        assertEquals("Second walkthrough", draft.title)
    }

    @Test
    fun leavingAsksOnlyWhenSomethingChanged() {
        val untouched = FormHarness()
        untouched.state.back()
        assertEquals(1, untouched.left)

        val typed = FormHarness()
        typed.state.edit { copy(title = "Framing") }
        typed.state.back()

        assertEquals(FormQuestion.Discard, typed.state.question)
        assertEquals(0, typed.left)
        typed.state.discard()
        assertEquals(1, typed.left)
    }

    @Test
    fun aRestoredFormHoldsWhatWasTypedAndStillKnowsItChanged() {
        val first = edit(custom)
        first.state.edit { copy(title = "Framing", place = "Studio 3").movedTo(LocalDate(2026, 10, 20)) }

        val again = FormHarness(key = series.key, events = first.events, restored = first.state.saved())

        assertEquals(first.form, again.form)
        again.state.back()
        assertEquals(FormQuestion.Discard, again.state.question)
        assertTrue(again.state.canSave)
    }
}
