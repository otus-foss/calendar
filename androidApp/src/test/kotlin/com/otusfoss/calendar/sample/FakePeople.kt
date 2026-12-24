package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.PeopleSearch
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.domain.HeldChange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDateRange

/** The people of the Figma designs. */
object SamplePeople {
    val mara = Person("mara@studio.test", "Mara König")
    val nina = Person("nina@studio.test", "Nina Rossi")
    val eli = Person("eli@studio.test", "Eli Baum")

    /** Mara's invitation of the designs, which clashes with the invoice hour of Friday, 16 October. */
    val printFairPlanning =
        Invitation(
            EventDetails(
                SampleEvents
                    .event(16, "10:30", "11:00", "Print fair planning", "Studio 3", SampleCalendars.work)
                    .copy(awaitsAnswer = true),
                people = listOf(Attendee(mara, organizer = true)),
            ),
            mara,
        )
}

/** Finds [people] by the start of any word in their name or address. The user is [own]. */
class FakePeopleSearch(
    private val people: List<Person> = listOf(SamplePeople.mara, SamplePeople.nina, SamplePeople.eli),
    private val own: Set<String> = emptySet(),
) : PeopleSearch {
    override suspend fun search(
        query: String,
        without: Set<String>,
    ): List<Person> =
        people.filterNot { it.email in without }.filter { person ->
            "${person.name} ${person.email}".split(' ', '@', '.').any { it.startsWith(query, ignoreCase = true) }
        }

    override suspend fun own(account: AccountKey): Set<String> = own
}

/** Answers with [known], and [Availability.Unknown] for everyone else. */
class FakeAvailabilitySource(
    private val known: Map<Person, Availability> = emptyMap(),
) : AvailabilitySource {
    override suspend fun of(
        people: List<Person>,
        days: LocalDateRange,
        account: AccountKey,
    ): Map<Person, Availability> = people.associateWith { known[it] ?: Availability.Unknown }
}

/** Invitations in memory, which records each answer in [answers], and what it was for in [scopes]. */
class FakeInvitationRepository(
    pending: List<Invitation> = listOf(SamplePeople.printFairPlanning),
) : InvitationRepository {
    override val pending = MutableStateFlow(pending)
    val answers = mutableListOf<Triple<OccurrenceKey, Answer, CalendarKey>>()
    val scopes = mutableListOf<SeriesScope?>()

    override suspend fun answer(
        occurrence: OccurrenceKey,
        answer: Answer,
        calendar: CalendarKey,
        scope: SeriesScope?,
    ): HeldChange {
        answers += Triple(occurrence, answer, calendar)
        scopes += scope
        val before = pending.value
        pending.update { all -> all.filter { it.event.occurrence.key != occurrence } }
        return FakeHeldChange { pending.value = before }
    }
}
