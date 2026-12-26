package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.testing.ALEX_HOME
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Who invites, when the user invites someone. The server says which address and which name. */
class OrganizerNameTest {
    private val events = EventsDevice()
    private val server = events.server

    /** The user as the organizer of a new meeting. */
    private suspend fun StoredEventRepository.organizer(): Person {
        val nina = Person("nina@home.test", "Nina Rossi")
        save(EventDraft(calendar = ALEX_HOME, title = "Review", time = hour(14, 12), people = listOf(nina)))
        return details(titled("Review").key).people.single { it.organizer }.person
    }

    private suspend fun TestScope.synced(): StoredEventRepository = with(events) { synced() }

    @Test
    fun theOrganizerGoesByTheirNameAlsoAfterARestart() =
        runTest {
            server.names = mapOf(HOME to "Alex Weber")
            synced()

            val repository = with(events) { started() }

            assertEquals(Person(HOME, "Alex Weber"), repository.organizer())
        }

    @Test
    fun anotherDefaultAddressBringsItsName() =
        runTest {
            server.addresses = listOf(HOME, OFFICE)
            server.names = mapOf(HOME to "Alex Weber", OFFICE to "Weber Studio")
            val repository = synced()

            server.defaultAddress = OFFICE
            events.calendars.sync.refresh()

            assertEquals(Person(OFFICE, "Weber Studio"), repository.organizer())
        }

    @Test
    fun aNameTheServerNoLongerHasIsNotGiven() =
        runTest {
            server.names = mapOf(HOME to "Alex Weber")
            val repository = synced()

            server.names = emptyMap()
            events.calendars.sync.refresh()

            assertEquals(Person(HOME), repository.organizer())
        }
}

private const val HOME = "alex@cal.test"
private const val OFFICE = "office@cal.test"
