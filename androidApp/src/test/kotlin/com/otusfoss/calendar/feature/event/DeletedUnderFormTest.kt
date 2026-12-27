package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A form whose event is deleted elsewhere while it is open. */
class DeletedUnderFormTest {
    private val walkthrough = SampleEvents.walkthrough

    private val weekly =
        walkthrough.copy(key = walkthrough.key.copy(recurrenceId = "2026-10-14T11:00:00"), repeats = true)
    private val nextWeek =
        weekly.copy(
            key = weekly.key.copy(recurrenceId = "2026-10-21T11:00:00"),
            time = EventTime(LocalDateTime(2026, 10, 21, 11, 0), LocalDateTime(2026, 10, 21, 12, 0)),
        )

    private fun openOn(
        event: Occurrence,
        vararg others: Occurrence,
        calendars: FakeCalendarRepository = FakeCalendarRepository(),
    ): FormHarness {
        val details = EventDetails(event, repeat = if (event.repeats) Repeat.Daily else Repeat.Never)
        val events = FakeEventRepository(listOf(event) + others, mapOf(event.key to details))
        return FormHarness(key = event.key, events = events, calendars = calendars)
    }

    private fun FormHarness.delete(event: Occurrence) {
        events.events.value = events.events.value.filterNot { it.key == event.key }
    }

    private fun FormHarness.saved() = state.save().let { saves.single().first }

    @Test
    fun savingMakesItAgainAsANewEventWithoutAQuestion() {
        val harness = openOn(walkthrough)
        harness.state.edit { copy(title = "Second walkthrough") }

        harness.delete(walkthrough)

        assertTrue(harness.state.canSave)
        val draft = harness.saved()
        assertNull(draft.key)
        assertNull(harness.state.question)
        assertEquals("Second walkthrough", draft.title)
        assertEquals(walkthrough.time, draft.time)
        assertEquals(walkthrough.calendar, draft.calendar)
    }

    @Test
    fun aFormRestoredAfterItsEventWentCanStillBeSaved() {
        val first = openOn(walkthrough)
        first.state.edit { copy(title = "Second walkthrough") }

        val again =
            FormHarness(
                key = walkthrough.key,
                events = FakeEventRepository(emptyList()),
                restored = first.state.saved(),
            )

        assertNull(again.saved().key)
    }

    @Test
    fun aSeriesThatIsGoneComesBackWithItsRule() {
        val harness = openOn(weekly)

        harness.delete(weekly)

        assertEquals(Repeat.Daily, harness.saved().repeat)
    }

    @Test
    fun oneTimeOfASeriesThatGoesOnComesBackAlone() {
        val harness = openOn(weekly, nextWeek)

        harness.delete(weekly)

        assertEquals(Repeat.Never, harness.saved().repeat)
    }

    @Test
    fun anEventDeletedWithItsCalendarGoesToTheDefaultOne() {
        val calendars = FakeCalendarRepository()
        val harness = openOn(walkthrough, calendars = calendars)

        harness.delete(walkthrough)
        calendars.accounts.value =
            SampleCalendars.accounts.map { account ->
                account.copy(calendars = account.calendars.filterNot { it.key == walkthrough.calendar })
            }

        assertTrue(harness.state.canSave)
        assertTrue(harness.saved().calendar != walkthrough.calendar)
    }
}
