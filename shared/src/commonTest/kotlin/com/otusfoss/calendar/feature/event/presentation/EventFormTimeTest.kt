package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.events.data.at
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.data.string
import com.otusfoss.calendar.core.events.domain.EventTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class EventFormTimeTest {
    private val open = OpenForm()

    private suspend fun TestScope.moment(): EventFormState =
        with(open) {
            synced(stored("Take pill", duration = "PT0S"))
            form(repository.listed().single().key)
        }

    @Test
    fun aMomentMovedToAnotherDayLastsAQuarterHour() =
        runTest {
            val form = moment()

            form.edit { movedTo(LocalDate(2026, 10, 15)) }
            form.save()
            open.send()

            assertEquals(
                EventTime(at(15, 9, 30), at(15, 9, 45)),
                open.repository
                    .listed()
                    .single()
                    .time,
            )
        }

    @Test
    fun aRenamedMomentKeepsNoLength() =
        runTest {
            val form = moment()

            form.edit { copy(title = "Vitamins") }
            form.save()
            open.send()

            assertEquals(
                "PT0S",
                open.server.events
                    .getValue("s")
                    .string("duration"),
            )
        }

    @Test
    fun allDayAfterAnEndAtMidnightStaysOnTheFirstDay() {
        val form =
            EventForm
                .new(at(14, 13), calendar = null, reminder = null)
                .endingOn(LocalDate(2026, 10, 15))
                .endingAt(LocalTime(12, 30))
                .endingAt(LocalTime(0, 0))

        val allDay = form.withAllDay(true, defaultReminder = null)

        assertEquals(EventTime.wholeDays(LocalDate(2026, 10, 14)), allDay.time)
        assertEquals(EventTime(at(14, 13), at(15, 0)), allDay.withAllDay(false, defaultReminder = null).time)
    }
}
