package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.people.domain.Person
import kotlin.test.Test
import kotlin.test.assertEquals

class InviteChangesTest {
    private val nina = Person("nina@studio.test", "Nina Rossi")
    private val eli = Person("eli@studio.test", "Eli Baum")
    private val mara = Person("mara@studio.test", "Mara König")

    @Test
    fun whoWasInvitedElsewhereStaysInvited() {
        val sent = applyInviteChanges(current = listOf(nina, mara), opened = listOf(nina), picked = listOf(nina, eli))

        assertEquals(listOf(nina, mara, eli), sent)
    }

    @Test
    fun whoWasRemovedElsewhereIsNotInvitedAgain() {
        val sent = applyInviteChanges(current = listOf(nina), opened = listOf(nina, eli), picked = listOf(nina, eli))

        assertEquals(listOf(nina), sent)
    }

    @Test
    fun whoTheUserRemovedGoesWhateverTheCaseOfTheAddress() {
        val there = Person("Eli@Studio.test", "Eli Baum")

        val sent = applyInviteChanges(current = listOf(nina, there), opened = listOf(nina, eli), picked = listOf(nina))

        assertEquals(listOf(nina), sent)
    }
}
