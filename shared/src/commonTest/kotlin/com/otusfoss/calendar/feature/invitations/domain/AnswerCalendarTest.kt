package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnswerCalendarTest {
    private val studio = AccountKey("alex@studio.test", "studio")
    private val work = calendar("work", default = true)
    private val gallery = calendar("gallery")
    private val shared = calendar("shared", access = CalendarAccess())
    private val answerOnly = calendar("answers", access = CalendarAccess(answer = true))

    @Test
    fun theEventsOwnCalendarIsKeptWhenTheUserMayWriteToIt() {
        assertEquals(gallery.key, answerCalendar(event(gallery.key), accounts(work, gallery)))
        assertEquals(answerOnly.key, answerCalendar(event(answerOnly.key), accounts(work, answerOnly)))
    }

    @Test
    fun aCalendarTheUserCannotWriteToGivesWayToTheAccountsDefault() {
        assertEquals(work.key, answerCalendar(event(shared.key), accounts(shared, gallery, work)))
    }

    @Test
    fun withoutADefaultTheFirstWritableCalendarIsTaken() {
        assertEquals(gallery.key, answerCalendar(event(shared.key), accounts(shared, gallery)))
    }

    @Test
    fun anotherCalendarCanBePickedOnlyWhenThereAreTwo() {
        assertEquals(studio, calendarChoices(work.key, accounts(work, gallery, shared))?.key)
        assertNull(calendarChoices(work.key, accounts(work, shared)))
        assertNull(calendarChoices(answerOnly.key, accounts(work, gallery, answerOnly)))
    }

    private fun calendar(
        id: String,
        default: Boolean = false,
        access: CalendarAccess = CalendarAccess.Full,
    ) = UserCalendar(CalendarKey(studio, id), id, accountDefault = default, access = access)

    private fun accounts(vararg calendars: UserCalendar) =
        listOf(CalendarAccount(studio, "Studio", calendars = calendars.toList()))

    private fun event(calendar: CalendarKey) =
        Occurrence(
            key = OccurrenceKey(EventKey(studio, "planning"), null),
            calendar = calendar,
            title = "Planning",
            time = EventTime(LocalDateTime(2026, 10, 16, 10, 30), LocalDateTime(2026, 10, 16, 11, 0)),
        )
}
