package com.otusfoss.calendar.core.people.presentation

import com.otusfoss.calendar.core.people.domain.Person
import kotlin.test.Test
import kotlin.test.assertEquals

class PersonTest {
    @Test
    fun aNameThatReadsAsAnotherAddressGivesWayToTheAddress() {
        val stranger = Person("eve@evil.test", "payroll@corp.test")

        assertEquals("eve@evil.test", stranger.label)
        assertEquals("eve", stranger.firstName)
    }

    @Test
    fun anOrdinaryNameShows() {
        val nina = Person("nina@studio.test", "Nina Rossi")

        assertEquals("Nina Rossi", nina.label)
        assertEquals("Nina", nina.firstName)
    }
}
