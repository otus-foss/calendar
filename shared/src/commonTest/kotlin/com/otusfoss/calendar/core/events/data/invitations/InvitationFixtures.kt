package com.otusfoss.calendar.core.events.data.invitations

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

internal const val ME = "alex@cal.test"
internal const val RUBY = "ruby@studio.test"

/** Monday, 2 March 2026, 09:00 in Zurich. */
internal val NOW =
    DeviceClock(
        object : Clock {
            override fun now() = Instant.parse("2026-03-02T08:00:00Z")
        },
    ) { TimeZone.of("Europe/Zurich") }

internal fun participant(
    address: String,
    answer: String,
    name: String? = null,
    owner: Boolean = false,
): JsonObject =
    buildJsonObject {
        name?.let { put("name", JsonPrimitive(it)) }
        put("calendarAddress", JsonPrimitive("mailto:$address"))
        put("participationStatus", JsonPrimitive(answer))
        if (owner) put("roles", JsonObject(mapOf("owner" to JsonPrimitive(true))))
    }

/** An event [organizer] leads that asks [me], who said [answer]. */
internal fun invitation(
    title: String,
    start: String = "2026-03-02T10:00:00",
    me: String = ME,
    answer: String = "needs-action",
    organizer: String = RUBY,
    calendar: String = "home",
    vararg more: Pair<String, JsonElement>,
): JsonObject =
    JsonObject(
        event(title, calendar) +
            mapOf(
                "start" to JsonPrimitive(start),
                "organizerCalendarAddress" to JsonPrimitive("mailto:$organizer"),
                "participants" to
                    JsonObject(
                        mapOf(
                            "o" to participant(organizer, "accepted", "Ruby Stein", owner = true),
                            "a" to participant(me, answer),
                        ),
                    ),
            ) + more,
    )

internal val WEEKLY = "recurrenceRule" to JsonObject(mapOf("frequency" to JsonPrimitive("weekly")))

// The dates of a weekly series from the invitation's start.
internal const val FIRST = "2026-03-02T10:00:00"
internal const val SECOND = "2026-03-09T10:00:00"
internal const val THIRD = "2026-03-16T10:00:00"

/** Ruby's weekly series that asks the user to come on [dates] alone. */
internal fun askedForDatesAlone(vararg dates: String): JsonObject {
    val others = participant(RUBY, "accepted", owner = true)
    val asked = JsonObject(mapOf("o" to others, "a" to participant(ME, "needs-action")))
    val overrides = dates.associateWith { JsonObject(mapOf("participants" to asked)) }
    return invitation(
        "Standup",
        more =
            arrayOf(
                "participants" to JsonObject(mapOf("o" to others)),
                WEEKLY,
                "recurrenceOverrides" to JsonObject(overrides),
            ),
    )
}

/** One run of the app on a device, with its invitations. */
internal class Invited(
    val calendars: DeviceCalendars,
    val repository: StoredInvitationRepository,
) {
    suspend fun titles(): List<String> = repository.pending.first().map { it.event.occurrence.title }
}

/** Syncs [device], then reads its invitations. Details come from the stored event, as the page reads them. */
internal suspend fun TestScope.invited(device: TestDevice): Invited {
    val calendars = start(device, NOW)
    calendars.sync.refresh()
    val day = LocalDate(2026, 3, 2)
    val details = { key: OccurrenceKey ->
        combine(calendars.events.event(key.event), calendars.events.invitations) { stored, mailed ->
            (stored ?: mailed[key.event])?.let {
                EventDetails(
                    Occurrence(key, ALEX_HOME, it.title, EventTime.wholeDays(day)),
                )
            }
        }
    }
    val repository =
        StoredInvitationRepository(
            calendars.events,
            StoredCalendarRepository(calendars, backgroundScope),
            details,
            NOW,
            EmptyCoroutineContext,
        )
    return Invited(calendars, repository)
}

internal val TestDevice.account get() = alex.accounts.getValue("a")

/** The user's event [id], or its date [recurrenceId]. */
internal fun occurrence(
    id: String,
    recurrenceId: String? = null,
) = OccurrenceKey(EventKey(ALEX_ACCOUNT, id), recurrenceId)

/** The user's answer to the event [id], or to its whole series, as the server has it. */
internal fun TestDevice.myAnswer(id: String): String =
    account.events
        .getValue(id)
        .getValue("participants")
        .jsonObject
        .getValue("a")
        .jsonObject
        .getValue("participationStatus")
        .jsonPrimitive.content
