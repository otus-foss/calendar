package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.invitations.domain.Attendance
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class StatusLinesTest {
    private val nina = Person("nina@studio.test", "Nina Rossi")
    private val eli = Person("eli@studio.test", "Eli Baum")
    private val ruby = Person("ruby@studio.test", "Ruby Stein")
    private val eliAtHome = Person("eli@home.test", "Eli Marti")
    private val names = Names(listOf(nina, eli, ruby))
    private val start = LocalDateTime(2026, 10, 14, 11, 0)
    private val meeting = EventTime(start, LocalDateTime(2026, 10, 14, 12, 0))

    @Test
    fun theLineUnderToSaysWhoIsBusyAndWhoIsFree() {
        val at = attendance(busy = listOf(eli), free = listOf(nina))

        assertEquals(StatusLine("Eli is busy at 11:00", "Nina is free"), inviteLine(at, names))
    }

    @Test
    fun severalPeopleAreNamedUpToThree() {
        assertEquals(StatusLine("Everyone is free"), inviteLine(attendance(free = listOf(nina, eli)), names))
        assertEquals("Eli and Nina are busy", inviteLine(attendance(busy = listOf(eli, nina)), names)?.title)
        assertEquals("A, B and C", listed(listOf("A", "B", "C")))
        assertEquals("A, B and 4 others", listed(listOf("A", "B", "C", "D", "E", "F")))
    }

    @Test
    fun unknownTimesAreSaidByName() {
        assertEquals(StatusLine("Ruby's times are unknown"), inviteLine(attendance(unknown = listOf(ruby)), names))
        assertEquals(
            "Times are unknown for Ruby and Nina",
            inviteLine(attendance(unknown = listOf(ruby, nina)), names)?.title,
        )
    }

    @Test
    fun sharedFirstNamesAreWrittenInFull() {
        assertEquals("Eli Baum", Names(listOf(eli, eliAtHome)).of(eli))
    }

    @Test
    fun theHeaderOfTheTimesCountsTheUserIn() {
        assertEquals("You and Eli are busy", availabilityDetail(attendance(userBusy = true, busy = listOf(eli)), names))
        assertEquals("You are busy", availabilityDetail(attendance(userBusy = true), names))
        assertEquals("Everyone is free", availabilityDetail(attendance(free = listOf(nina)), names))
        assertEquals(
            "Eli is busy, Ruby's times are unknown",
            availabilityDetail(attendance(busy = listOf(eli), unknown = listOf(ruby)), names),
        )
    }

    @Test
    fun onlyTheFirstPartOfALineStartsWithACapital() {
        val two = listOf(ruby, nina)

        assertEquals(
            "You are busy, times are unknown for Ruby and Nina",
            availabilityDetail(attendance(userBusy = true, unknown = two), names),
        )
        assertEquals(
            StatusLine("Eli is busy at 11:00", "Nina is free, times are unknown for Ruby and Eli"),
            inviteLine(attendance(busy = listOf(eli), free = listOf(nina), unknown = listOf(ruby, eli)), names),
        )
        assertEquals(
            StatusLine("Eli is free", "Times are unknown for Ruby and Nina"),
            inviteLine(attendance(free = listOf(eli), unknown = two), names),
        )
    }

    @Test
    fun aWholeDayIsSentWithoutAClockTime() {
        val days = EventTime(LocalDateTime(2026, 10, 14, 0, 0), LocalDateTime(2026, 10, 15, 0, 0), allDay = true)

        assertEquals(SendInvites, sendWords(days, days, busy = true) { "" })
    }

    @Test
    fun theButtonSaysWhatSendingDoes() {
        val later = EventTime(LocalDateTime(2026, 10, 15, 9, 0), LocalDateTime(2026, 10, 15, 10, 0))
        val day = { _: Any -> "Thu 15 Oct" }

        assertEquals(SendInvites, sendWords(meeting, meeting, busy = false, day))
        assertEquals(
            SendWords("Keep 11:00 and send", "Keep 11:00"),
            sendWords(meeting, meeting, busy = true, day),
        )
        assertEquals(
            SendWords("Move to Thu 15 Oct, 09:00 and send", "Move to Thu 15 Oct, 09:00"),
            sendWords(meeting, later, busy = false, day),
        )
        assertEquals("Thu 15 Oct, 09:00 to 10:00", proposedTime(meeting, later, day))
    }

    private fun attendance(
        userBusy: Boolean = false,
        busy: List<Person> = emptyList(),
        free: List<Person> = emptyList(),
        unknown: List<Person> = emptyList(),
    ) = Attendance(userBusy, busy.associateWith { start }, free, unknown)
}
