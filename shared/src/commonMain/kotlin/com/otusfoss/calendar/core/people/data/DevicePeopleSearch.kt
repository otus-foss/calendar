package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.people.domain.PeopleSearch
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.StoredEvents
import com.otusfoss.calendar.core.text.words
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext

/**
 * Searches the people of [events] together with what [servers] know, contacts and directory
 * entries. [logins] are the names the user signs in with, which count as theirs beside the
 * addresses [calendars] has. The user is never found.
 */
internal class DevicePeopleSearch(
    private val events: StoredEvents,
    private val calendars: CalendarRepository,
    private val servers: suspend () -> List<ServerPerson>,
    private val logins: suspend () -> List<String>,
    private val clock: DeviceClock = DeviceClock(),
    private val work: CoroutineContext = Dispatchers.Default,
) : PeopleSearch {
    @Volatile
    private var memo: Memo? = null

    override suspend fun search(query: String): List<Person> {
        val starts = query.words()
        if (starts.isEmpty()) return emptyList()
        val stored = events.events.filterNotNull().first()
        val fromServers = servers()
        val addresses =
            calendars.accounts
                .filterNotNull()
                .first()
                .flatMap { it.addresses }
        val own = (addresses + logins()).map { it.lowercase() }.toSet()
        return withContext(work) {
            (fromServers.map { KnownPerson(it.email, it.name, it.contact) } + met(stored))
                .filterNot { it.email.lowercase() in own }
                .oneEach()
                .filter { it.matches(starts) }
                .sortedWith(ClosestFirst)
                .take(MOST)
                .map { Person(it.email, it.name) }
        }
    }

    // Thousands of events are read once, not on every key the user types.
    private fun met(stored: Map<EventKey, CalendarEvent>): List<KnownPerson> {
        val kept = memo?.takeIf { it.events === stored }
        if (kept != null) return kept.people
        val people = metPeople(stored.values, clock.now())
        memo = Memo(stored, people)
        return people
    }

    private class Memo(
        val events: Map<EventKey, CalendarEvent>,
        val people: List<KnownPerson>,
    )

    private companion object {
        const val MOST = 20
    }
}
