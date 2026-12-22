package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.FakeAccount
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.EmptyCoroutineContext

internal val ZURICH = TimeZone.of("Europe/Zurich")
internal val OCTOBER = LocalDate(2026, 10, 1)..LocalDate(2026, 10, 31)

/** Alex's device with its server, a zone that tests can move, and the events read from it. */
internal class EventsDevice(
    val device: TestDevice = TestDevice(),
) {
    val server: FakeAccount = device.alex.accounts.getValue("a")
    var zone = ZURICH
    lateinit var calendars: DeviceCalendars
        private set

    /** One run of the app that has synced. */
    suspend fun TestScope.synced(): StoredEventRepository {
        val repository = started()
        calendars.sync.refresh()
        return repository
    }

    /** One run of the app, with only what the device kept. */
    fun TestScope.started(): StoredEventRepository {
        calendars = start(device)
        return StoredEventRepository(calendars, DeviceClock(zone = { zone }), EmptyCoroutineContext)
    }
}

internal suspend fun StoredEventRepository.listed(days: LocalDateRange = OCTOBER): List<Occurrence> =
    occurrences(days).first()

internal suspend fun StoredEventRepository.titled(
    title: String,
    days: LocalDateRange = OCTOBER,
): Occurrence = listed(days).first { it.title == title }

internal suspend fun StoredEventRepository.details(key: OccurrenceKey): EventDetails = checkNotNull(event(key).first())

/** A stored event of an hour in Zurich, in the calendar `home`, with [extra] over it. */
internal fun stored(
    title: String,
    start: String = "2026-10-14T09:30:00",
    duration: String? = "PT1H",
    zone: String? = "Europe/Zurich",
    vararg extra: Pair<String, JsonElement>,
): JsonObject =
    JsonObject(
        buildJsonObject {
            put("@type", "Event")
            put("uid", "uid-$title")
            put("title", title)
            put("start", start)
            if (duration != null) put("duration", duration)
            if (zone != null) put("timeZone", zone)
            putJsonObject("calendarIds") { put("home", true) }
        } + extra,
    )

internal fun text(value: String) = JsonPrimitive(value)

internal fun flag(value: Boolean) = JsonPrimitive(value)

/** A repeating rule of [frequency], with [extra] parts. */
internal fun rule(
    frequency: String,
    vararg extra: Pair<String, JsonElement>,
): Pair<String, JsonElement> = "recurrenceRule" to JsonObject(mapOf("frequency" to text(frequency)) + extra)

/** The participants of an event Alex's `mine` organizes or is invited to. */
internal fun people(vararg participants: Triple<String, String, Boolean>): Pair<String, JsonElement> =
    "participants" to
        buildJsonObject {
            participants.forEachIndexed { index, (email, status, owner) ->
                putJsonObject("p$index") {
                    put("calendarAddress", "mailto:$email")
                    put("participationStatus", status)
                    if (owner) putJsonObject("roles") { put("owner", true) }
                }
            }
        }

internal fun guest(
    email: String,
    status: String = "needs-action",
) = Triple(email, status, false)

internal fun organizer(email: String) = Triple(email, "accepted", true)

/** A display alert [offset] from the start. */
internal fun alert(
    offset: String,
    action: String = "display",
): JsonObject =
    buildJsonObject {
        put("@type", "Alert")
        putJsonObject("trigger") {
            put("@type", "OffsetTrigger")
            put("offset", offset)
        }
        put("action", action)
    }

internal fun alerts(vararg list: JsonObject): Pair<String, JsonElement> =
    "alerts" to JsonObject(list.mapIndexed { index, alert -> "a$index" to alert }.toMap())
