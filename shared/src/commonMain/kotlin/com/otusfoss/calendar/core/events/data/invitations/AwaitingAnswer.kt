package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import com.otusfoss.core.jmap.calendars.isOrganizer
import com.otusfoss.core.jmap.calendars.participation
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.EventOccurrence
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import com.otusfoss.core.jmap.calendars.recurrence.occurrences
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The user as `participationStatus` finds them: by each of the account's [addresses]. */
internal fun identities(addresses: List<String>): List<ParticipantIdentity> =
    addresses.map { ParticipantIdentity(id = "", calendarAddress = MAILTO + it.withoutMailto()) }

/**
 * Whether this event, or one occurrence of a series, waits for the answer of the user, who takes
 * part as one of [addresses]: it is not called off, they have not answered, and someone else
 * organizes it.
 */
internal fun CalendarEvent.awaitsAnswer(addresses: List<String>): Boolean {
    val mine = participation(identities(addresses))?.value ?: return false
    val organizedByMe = addresses.any { it.withoutMailto().equals(organizer?.withoutMailto(), ignoreCase = true) }
    return status != CANCELLED && mine.participationStatus == ParticipationStatus.NeedsAction.value &&
        !isOrganizer(mine) && !organizedByMe
}

/** Who organizes the event; null when nobody does, so nobody waits for an answer. */
internal fun CalendarEvent.organizingPerson(): Person? {
    val address = organizer ?: return null
    val leader = participants.values.firstOrNull { it.hasAddress(address) }
    return Person(leader?.email ?: address.withoutMailto(), leader?.name)
}

/** Whether anyone takes part, in the event or in one of its occurrences. Most events have nobody. */
internal val CalendarEvent.namesPeople: Boolean
    get() =
        PARTICIPANTS in json ||
            overrides.values.any { patch -> (patch as? JsonObject)?.keys.orEmpty().any { it.startsWith(PARTICIPANTS) } }

/**
 * The next time this event takes place that has not ended at [now] and waits for the user's answer;
 * null when none does.
 */
internal fun CalendarEvent.nextAwaiting(
    addresses: List<String>,
    now: LocalDateTime,
    zone: TimeZone,
): EventOccurrence? {
    val waits = { one: EventOccurrence -> one.end > now && one.event.awaitsAnswer(addresses) }
    if (!isRecurring) return once(zone)?.takeIf(waits)
    return lastAwaitingDay(addresses, now.date)?.let { last ->
        spans(now.date, last).firstNotNullOfOrNull {
            occurrences(it.start, it.endInclusive, zone).firstOrNull(waits)
        }
    }
}

private fun CalendarEvent.once(zone: TimeZone): EventOccurrence? =
    period(zone)?.let { EventOccurrence(null, this, it.start, it.end) }

/**
 * The last day a series can hold an occurrence that waits. A series the user has not answered can
 * wait at any later date. In an answered one only an override can ask again, so an endless series
 * the user accepted is not walked through.
 */
private fun CalendarEvent.lastAwaitingDay(
    addresses: List<String>,
    today: LocalDate,
): LocalDate? {
    val mine = participation(identities(addresses))?.value
    if (mine?.participationStatus == ParticipationStatus.NeedsAction.value) {
        return today.plus(SEARCH_YEARS, DateTimeUnit.YEAR)
    }
    return overrides.keys
        .mapNotNull {
            LocalDateTime.Formats.ISO
                .parseOrNull(it)
                ?.date
        }.maxOrNull()
        ?.plus(1, DateTimeUnit.YEAR)
}

/** Ever longer stretches of days from [today] to [last], so a near occurrence is found cheaply. */
private fun spans(
    today: LocalDate,
    last: LocalDate,
): Sequence<LocalDateRange> =
    SPAN_ENDS
        .asSequence()
        .map { minOf(today.plus(it, DateTimeUnit.DAY), last) }
        .distinct()
        .runningFold(today..today) { before, end -> before.endInclusive..end }
        .drop(1)

private val CalendarEvent.overrides: Map<String, JsonElement>
    get() = (json["recurrenceOverrides"] as? JsonObject).orEmpty()

private fun String.withoutMailto(): String =
    if (startsWith(MAILTO, ignoreCase = true)) substring(MAILTO.length) else this

private const val MAILTO = "mailto:"
private const val PARTICIPANTS = "participants"
private const val CANCELLED = "cancelled"
private const val SEARCH_YEARS = 30

private const val A_MONTH = 32
private const val A_YEAR = 370
private const val FIVE_YEARS = 1_850
private const val ANY_RULE = 11_000

/** How far the stretches that are searched reach, in days. */
private val SPAN_ENDS = listOf(A_MONTH, A_YEAR, FIVE_YEARS, ANY_RULE)
