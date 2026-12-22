package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.people.domain.Person
import kotlin.test.Test
import kotlin.test.assertEquals

class TypedPeopleTest {
    @Test
    fun bothFormsOfAnAddressAreRead() {
        val read = typedPeople("nina@studio.test, Eli Baum <eli@studio.test>; \"Rossi, Nina\" <n@home.test>,")

        assertEquals(
            listOf(
                Person("nina@studio.test"),
                Person("eli@studio.test", "Eli Baum"),
                Person("n@home.test", "Rossi, Nina"),
            ),
            read.people,
        )
        assertEquals("", read.rest)
    }

    @Test
    fun whatDoesNotLookLikeAnAddressStays() {
        val read = typedPeople("nina, alex@studio, eli@studio.test")

        assertEquals(listOf(Person("eli@studio.test")), read.people)
        assertEquals("nina, alex@studio", read.rest)
    }
}
