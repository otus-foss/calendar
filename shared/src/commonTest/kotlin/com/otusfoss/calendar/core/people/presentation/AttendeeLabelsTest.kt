package com.otusfoss.calendar.core.people.presentation

import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Person
import kotlin.test.Test
import kotlin.test.assertEquals

class AttendeeLabelsTest {
    private val nina = Person("nina@studio.test", "Nina Rossi")

    @Test
    fun someoneInvitedReadsAsTheyAnswered() {
        assertEquals("Accepted", Attendee(nina, Answer.Accepted).status)
        assertEquals("Maybe", Attendee(nina, Answer.Maybe).status)
        assertEquals("Declined", Attendee(nina, Answer.Declined).status)
        assertEquals("Pending", Attendee(nina).status)
    }

    @Test
    fun theOrganizerReadsAsOrganizerWhateverTheyAnswered() {
        assertEquals("Organizer", Attendee(nina, organizer = true).status)
        assertEquals("Organizer", Attendee(nina, Answer.Accepted, organizer = true).status)
    }
}
