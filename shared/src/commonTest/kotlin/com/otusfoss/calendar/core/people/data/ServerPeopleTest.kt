package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

private val CONTACT = ServerPerson("ruby@studio.test", "Ruby Stein", contact = true)
private val DIRECTORY = ServerPerson("eli@cal.test", "Eli Baum")

@OptIn(ExperimentalCoroutinesApi::class)
class ServerPeopleTest {
    private val store = InMemoryStringMapStore()
    private val logins = TestDevice(ALEX).logins
    private val server =
        FakePeopleServer().apply {
            cards += card("c", "Ruby Stein", "ruby@studio.test")
            principals += principal("e", "Eli Baum", "eli@cal.test")
        }

    @Test
    fun contactsAndTheDirectoryAreRead() =
        runTest {
            assertEquals(listOf(CONTACT, DIRECTORY), people().all())
        }

    @Test
    fun aCardThatCannotBeReadLeavesTheOtherPeople() =
        runTest {
            server.cards +=
                Json
                    .parseToJsonElement("""{"id": "x", "emails": {"e": {"@type": "Phone"}}}""")
                    .jsonObject

            assertEquals(listOf(CONTACT, DIRECTORY), people().all())
        }

    @Test
    fun whatWasReadAnswersFromTheDeviceWhileTheServerIsAway() =
        runTest {
            people().all()
            server.offline = true

            assertEquals(listOf(CONTACT, DIRECTORY), people().all())
        }

    @Test
    fun aServerThatDoesNotAnswerOnlyLeavesItsPeopleOut() =
        runTest {
            server.silent = true

            assertEquals(emptyList(), people().all())
        }

    @Test
    fun anOldAnswerIsReadAgainBehindTheSearch() =
        runTest {
            val people = people()
            people.all()
            server.cards += card("d", "Nina Rossi", "nina@studio.test")
            advanceTimeBy(6.minutes)

            val atOnce = people.all()
            runCurrent()
            testScheduler.advanceUntilIdle()

            assertEquals(2, atOnce.size)
            assertEquals(3, people.all().size)
        }

    @Test
    fun aRemovedLoginTakesItsPeopleWithIt() =
        runTest {
            val people = people()
            people.all()

            people.removed(ALEX.id)

            assertEquals(emptyMap(), store.read().filterValues { "ruby" in it })
        }

    private fun TestScope.people(): ServerPeople {
        val connections = with(server) { connections(logins) }
        return ServerPeople(connections, store, backgroundScope, EmptyCoroutineContext, testScheduler.timeSource)
    }
}
