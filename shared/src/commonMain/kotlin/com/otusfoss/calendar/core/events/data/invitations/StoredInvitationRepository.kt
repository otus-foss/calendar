package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.events.data.Participation
import com.otusfoss.calendar.core.events.data.names
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.StoredEvents
import com.otusfoss.calendar.core.sync.data.answer
import com.otusfoss.calendar.core.sync.data.identityOf
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes

/**
 * The invitations among [events], in calendars the user has added and may answer in, as [calendars]
 * says. [details] reads one occurrence as its page shows it; `app` passes `EventRepository.event`.
 * The same event in two accounts is two invitations. One that is only in a mail so far is answered as
 * a whole, since no calendar holds the event that one date's answer would go into.
 */
class StoredInvitationRepository(
    private val events: StoredEvents,
    private val calendars: CalendarRepository,
    private val details: (OccurrenceKey) -> Flow<EventDetails?>,
    private val clock: DeviceClock = DeviceClock(),
    private val work: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
) : InvitationRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override val pending: Flow<List<Invitation>> =
        combine(
            events.events.filterNotNull(),
            events.invitations,
            events.calendars.filterNotNull(),
            calendars.accounts.filterNotNull(),
            everyMinute(),
        ) { stored, mailed, raw, accounts, _ -> waiting(stored.entries + mailed.entries, answerable(accounts, raw)) }
            .flowOn(work)
            .distinctUntilChanged()
            .flatMapLatest(::described)

    override suspend fun answer(
        occurrence: OccurrenceKey,
        answer: Answer,
        calendar: CalendarKey,
        scope: SeriesScope?,
    ): HeldChange {
        require(scope != SeriesScope.Following) { "an answer never splits the organizer's series" }
        val event = occurrence.event
        require(calendar.account == event.account) { "an invitation stays in its account" }
        val addresses =
            calendars.accounts
                .filterNotNull()
                .first()
                .firstOrNull { it.key == event.account }
                ?.addresses
                .orEmpty()
        val stored = events.events.filterNotNull().first()[event] ?: events.invitations.value[event]
        // An answer nobody takes would send nothing, and still read as saved.
        val mine = stored?.takeIf { it.names(addresses) }
        return when {
            mine == null -> ImpossibleChange
            event.onlyInMail -> events.hold { answer(calendar, mine, addresses.map { identityOf(it) }, answer.status) }
            else -> mine.answered(occurrence, scope, addresses, answer.status, calendar)
        }
    }

    private suspend fun CalendarEvent.answered(
        occurrence: OccurrenceKey,
        scope: SeriesScope?,
        addresses: List<String>,
        status: ParticipationStatus,
        calendar: CalendarKey,
    ): HeldChange {
        val patch =
            answered(occurrence.recurrenceId, scope, addresses, status, clock.zone()) ?: return ImpossibleChange
        return events.hold {
            if (calendar.id in calendarIds) {
                patch(occurrence.event, patch, notify = true)
            } else {
                move(occurrence.event, calendar, patch, notify = true)
            }
        }
    }

    private fun waiting(
        stored: Set<Map.Entry<EventKey, CalendarEvent>>,
        answerable: Map<CalendarKey, List<String>>,
    ): List<Waiting> {
        val now = clock.now()
        val zone = clock.zone()
        return stored
            .filter { it.value.namesPeople }
            .mapNotNull { (key, event) ->
                val addresses =
                    event.calendarIds.firstNotNullOfOrNull { answerable[CalendarKey(key.account, it)] }
                        ?: return@mapNotNull null
                val next = event.nextAwaiting(addresses, now, zone) ?: return@mapNotNull null
                val organizer = Participation(next.event, addresses).organizer ?: return@mapNotNull null
                val occurrence = OccurrenceKey(key, next.recurrenceId?.format(LocalDateTime.Formats.ISO))
                Waiting(occurrence, organizer, next.start, next.event.title)
            }.sortedWith(compareBy<Waiting> { it.start }.thenBy { it.title })
    }

    private fun described(waiting: List<Waiting>): Flow<List<Invitation>> =
        if (waiting.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(waiting.map(::described)) { it.filterNotNull() }
        }

    private fun described(one: Waiting): Flow<Invitation?> =
        details(one.key).map { read -> read?.let { Invitation(it, one.organizer) } }

    /** What waits, before its details are read. */
    private data class Waiting(
        val key: OccurrenceKey,
        val organizer: Person,
        val start: LocalDateTime,
        val title: String,
    )
}

/** An invitation leaves when its event ends, which no change of the events says. */
private fun everyMinute(): Flow<Unit> =
    flow {
        while (true) {
            emit(Unit)
            delay(1.minutes)
        }
    }

/** The calendars whose invitations the user can answer, with the addresses they take part as. */
private fun answerable(
    accounts: List<CalendarAccount>,
    raw: Map<CalendarKey, JsonObject>,
): Map<CalendarKey, List<String>> =
    accounts
        .flatMap { account ->
            account.calendars
                .filter { it.access.answer && raw[it.key].subscribed() }
                .map { it.key to account.addresses }
        }.toMap()

/** A calendar someone shared shows nothing until the user adds it. */
private fun JsonObject?.subscribed(): Boolean = (this?.get("isSubscribed") as? JsonPrimitive)?.booleanOrNull != false

private val Answer.status: ParticipationStatus
    get() =
        when (this) {
            Answer.Accepted -> ParticipationStatus.Accepted
            Answer.Maybe -> ParticipationStatus.Tentative
            Answer.Declined -> ParticipationStatus.Declined
        }
