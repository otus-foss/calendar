package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.feature.event.presentation.FormQuestion
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A form whose event becomes a series, or stops being one, on another device while it is open. */
class SeriesUnderFormTest {
    private val single = EventDetails(SampleEvents.walkthrough)
    private val first = single.occurrence.key.copy(recurrenceId = "2026-10-14T11:00:00")
    private val series = EventDetails(single.occurrence.copy(key = first, repeats = true), repeat = Repeat.Daily)

    /** A form of [opened] with a new title, whose event is [now] another. */
    private fun retitled(
        opened: EventDetails,
        now: EventDetails,
    ): FormHarness {
        val key = opened.occurrence.key
        val events = FakeEventRepository(listOf(opened.occurrence), mapOf(key to opened))
        val harness = FormHarness(key = key, events = events)
        harness.state.edit { copy(title = "Second walkthrough") }
        events.change(key, now)
        harness.state.save()
        return harness
    }

    @Test
    fun anEventThatBecameASeriesAsksWhichOfItsEventsChange() {
        val harness = retitled(single, now = series)

        assertEquals(FormQuestion.Scope(onlyThis = true), harness.state.question)
        assertEquals(0, harness.saves.size)

        harness.state.pickScope(SeriesScope.This)
        val (draft, scope) = harness.saves.single()
        assertEquals(first, draft.key)
        assertEquals(Repeat.Daily, draft.repeat)
        assertEquals(SeriesScope.This, scope)
    }

    @Test
    fun aSeriesThatEndedOnTheOpenDateSavesWithoutAQuestion() {
        val harness = retitled(series, now = single)

        assertNull(harness.state.question)
        assertEquals(
            single.occurrence.key,
            harness.saves
                .single()
                .first.key,
        )
    }

    @Test
    fun aDateThatWentWithItsSeriesComesBackAlone() {
        val nextWeek = EventTime(LocalDateTime(2026, 10, 21, 11, 0), LocalDateTime(2026, 10, 21, 12, 0))
        val second = series.occurrence.copy(key = first.copy(recurrenceId = "2026-10-21T11:00:00"), time = nextWeek)
        val stays = single.copy(people = listOf(Attendee(SamplePeople.nina)), otherDate = true)

        val harness = retitled(series.copy(second), now = stays)

        val draft = harness.saves.single().first
        assertNull("The meeting that stays is another one", draft.key)
        assertEquals(nextWeek, draft.time)
        assertEquals(Repeat.Never, draft.repeat)
        assertEquals(emptyList<Any>(), draft.people)
    }
}
