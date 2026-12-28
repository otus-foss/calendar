package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.data.calendar
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.storage.StoreSpec
import com.otusfoss.calendar.core.storage.TextCodec
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarOrder
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.isCancellation
import com.otusfoss.core.jmap.calendars.isNewerThan
import com.otusfoss.core.jmap.calendars.isRequest
import com.otusfoss.core.jmap.calendars.isSameOccurrence
import com.otusfoss.core.jmap.calendars.period
import com.otusfoss.core.jmap.calendars.recurrence.isRecurring
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Where a mail is. One in Trash or gone for good still says that an older one no longer counts. */
@Serializable
internal enum class MailPlace { Kept, Trash, Junk, Gone }

/** A mail that brought an invitation, a change of one, or its cancellation, with the [event] in its file. */
@Serializable
internal data class InvitationMail(
    val id: String,
    val receivedAt: String,
    val place: MailPlace,
    val event: CalendarEvent,
)

/** The invitations in one account's mail whose events are in none of its calendars. */
@Serializable
internal data class MailInvitations(
    /** The `Email` state the mails were read at; null before the first read. */
    val state: String? = null,
    val mails: List<InvitationMail> = emptyList(),
    /** The uids of invitations that were in a calendar, so a deleted event does not ask again. */
    val answered: Set<String> = emptySet(),
) {
    /** The events that ask for an answer, by uid. */
    fun pending(): Map<String, CalendarEvent> =
        mails
            .filter { it.place != MailPlace.Junk }
            .groupBy { it.event.uid.orEmpty() }
            .mapNotNull { (uid, versions) -> versions.current()?.let { uid to it } }
            .toMap()

    /** Whether its organizer called off [event], an invitation a mail brought. */
    fun calledOff(event: CalendarEvent): Boolean {
        val others =
            mails
                .map { it.event }
                .filter { it.uid == event.uid && it.organizerAddress == event.organizerAddress && !it.isRequest }
        return event.isCancelledBy(others)
    }

    /** Without the invitations whose [uids] a calendar has, which it remembers. */
    fun answering(uids: Set<String>): MailInvitations {
        val met = mails.mapNotNullTo(HashSet()) { mail -> mail.event.uid?.takeIf { it in uids || it in answered } }
        return if (met.isEmpty()) {
            this
        } else {
            copy(
                mails = mails.filterNot { it.event.uid in met },
                answered =
                    answered + met,
            )
        }
    }

    /**
     * Without what can no longer ask at [now] in [zone]: events that ended, and those with no mail left.
     * While a version of an event can still ask, the other versions and cancellations stay, also
     * those whose own time is over, since they may be the newer word.
     */
    fun pruned(
        now: LocalDateTime,
        zone: TimeZone,
    ): MailInvitations {
        val (running, over) = mails.partition { !it.event.hasEnded(now, zone) }
        val asked = running.filter { it.event.isRequest }.mapTo(HashSet()) { it.event.uid }
        val open = (running + over.filter { it.event.uid in asked }).sortedByDescending { it.receivedAt }.take(MAX_KEPT)
        val left = open.filter { it.place != MailPlace.Gone }.mapTo(HashSet()) { it.event.uid }
        return copy(mails = open.filter { it.event.uid in left })
    }
}

/** The event the mails about one `uid` ask about: its newest version, unless it was called off or thrown away. */
private fun List<InvitationMail>.current(): CalendarEvent? {
    // Whoever used the uid first owns it, so nobody else can change or call off the event.
    val organizer = minBy { it.receivedAt }.event.organizerAddress
    val (asking, others) = filter { it.event.organizerAddress == organizer }.partition { it.event.isRequest }
    val cancellations = others.map { it.event }
    // A change of one date says nothing about the rest of the series.
    val whole = asking.filter { it.event.recurrenceId == null }.ifEmpty { asking }
    return whole
        .groupBy { it.event.recurrenceId }
        .values
        .map { it.newest() }
        .firstOrNull { it.place == MailPlace.Kept && !it.event.isCancelledBy(cancellations) }
        ?.event
}

/** Of equal versions one that is kept, then the one that came last. */
private fun List<InvitationMail>.newest(): InvitationMail =
    sortedWith(compareBy({ it.place == MailPlace.Kept }, { it.receivedAt }))
        .reduce { newest, next -> if (newest.event.isNewerThan(next.event)) newest else next }

private fun CalendarEvent.isCancelledBy(cancellations: List<CalendarEvent>): Boolean =
    isCancelled ||
        cancellations.any { (it.recurrenceId == null || it.isSameOccurrence(this)) && !isNewerThan(it) }

private fun CalendarEvent.hasEnded(
    now: LocalDateTime,
    zone: TimeZone,
): Boolean = !isRecurring && period(zone)?.let { it.end <= now } != false

/** The organizer's bare address, without regard to case; null when nobody organizes the event. */
internal val CalendarEvent.organizerAddress: String? get() = organizer?.bareAddress()?.lowercase()

/**
 * The invitations that are only in a mail so far, by the key they have until they are answered. They
 * are not among the events, so only the Invitations list and an invitation's page show them. Each is
 * in the calendar its answer goes to unless the user picks another.
 */
internal fun CopyState.mailedInvitations(): Map<EventKey, CalendarEvent> {
    val asked = mail.mapValues { it.value.pending() }.filterValues { it.isNotEmpty() }
    if (asked.isEmpty()) return emptyMap()
    val held = events.entries.mapTo(HashSet()) { (key, event) -> key.account to event.uid }
    val answered = waiting.mapNotNullTo(HashSet()) { change -> change.uid()?.let { change.account to it } }
    val shown = shownCalendars()
    return asked
        .flatMap { (account, invitations) ->
            val calendar = shown.filterKeys { it.account == account }.values.forAnswers()
            invitations
                .filterKeys { calendar != null && account to it !in held && account to it !in answered }
                .map { (uid, event) -> EventKey.ofInvitation(account, uid) to event.placedIn(calendar.orEmpty()) }
        }.toMap()
}

/**
 * The id of the default calendar, else of the first one, that the user added, that takes new events,
 * and in which they may answer. Any other would leave the invitation unlisted.
 */
private fun Collection<JsonObject>.forAnswers(): String? {
    val open =
        mapNotNull { it.calendar() }
            .filter { it.isSubscribed && it.myRights.mayWriteAll && it.myRights.mayRSVP }
            .sortedWith(CalendarOrder)
    return (open.firstOrNull { it.isDefault } ?: open.firstOrNull())?.id
}

private fun CalendarEvent.placedIn(calendarId: String): CalendarEvent =
    CalendarEvent(JsonObject(json + (CALENDAR_IDS to JsonObject(mapOf(calendarId to JsonPrimitive(true))))))

/** The invitations in mail, by login, then account. */
internal object MailInvitationStore : StoreSpec<String, Map<String, MailInvitations>>(
    "mail_invitations",
    TextCodec.Text,
    TextCodec.json(MapSerializer(String.serializer(), MailInvitations.serializer())),
    commit = true,
)

/** How many mails of an account are kept, the newest, so nobody can fill the device by writing to it. */
private const val MAX_KEPT = 500
