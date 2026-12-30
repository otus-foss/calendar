package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.people.domain.Answer
import kotlin.test.Test
import kotlin.test.assertEquals

class ChangeLabelsTest {
    @Test
    fun oneChangeReadsAsTheDesignHasIt() {
        assertEquals("Event deleted", HeldKind.Deleted.text(1))
        assertEquals("Invitation accepted", Answer.Accepted.heldKind.text(1))
        assertEquals("Marked as maybe", Answer.Maybe.heldKind.text(1))
        assertEquals("Invitation declined", Answer.Declined.heldKind.text(1))
    }

    @Test
    fun severalChangesAreCounted() {
        assertEquals("2 events deleted", HeldKind.Deleted.text(2))
        assertEquals("2 invitations accepted", Answer.Accepted.heldKind.text(2))
        assertEquals("3 invitations marked as maybe", Answer.Maybe.heldKind.text(3))
        assertEquals("2 invitations declined", Answer.Declined.heldKind.text(2))
    }
}
