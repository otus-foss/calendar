package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InvitePeopleStateTest {
    private val nina = Person("nina@studio.test", "Nina Rossi")
    private val state = InvitePeopleState(listOf(nina))

    @Test
    fun aSeparatorTurnsAnAddressIntoAChip() {
        state.type("eli@studio.test,")

        assertEquals(listOf(nina, Person("eli@studio.test")), state.people)
        assertEquals("", state.typed)
    }

    @Test
    fun nobodyIsInTheLineTwice() {
        state.type("NINA@studio.test;")

        assertEquals(listOf(nina), state.people)
    }

    @Test
    fun anAddressOfTheUsersOwnLeavesNoChipAndNoText() {
        state.leaveOut(setOf("alex@cal.test"))

        state.type("Alex@CAL.test,")

        assertEquals(listOf(nina), state.people)
        assertEquals("", state.typed)
    }

    @Test
    fun anOwnAddressTypedBeforeTheyAreReadComesOffTheLine() {
        state.type("alias@cal.test, eli@studio.test,")

        state.leaveOut(setOf("alias@cal.test"))

        assertEquals(listOf(nina, Person("eli@studio.test")), state.people)
    }

    @Test
    fun aChipGoesBackIntoTheFieldToBeCorrected() {
        state.edit(0)

        assertEquals(emptyList(), state.people)
        assertEquals("Nina Rossi <nina@studio.test>", state.typed)
    }

    @Test
    fun leavingTheTimesLeavesTheEventWhereItIs() {
        state.showTimes()
        state.moved = EventTime(LocalDateTime(2026, 10, 14, 10, 15), LocalDateTime(2026, 10, 14, 11, 15))
        state.closeTimes()

        assertNull(state.moved)
    }

    @Test
    fun whatIsNoAddressYetStaysBesideAChipThatGoesBackIntoTheField() {
        state.type("eli@studio")
        state.edit(0)

        assertEquals("eli@studio, Nina Rossi <nina@studio.test>", state.typed)
    }
}
