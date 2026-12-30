package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.FakeAccount
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.asStored
import com.otusfoss.calendar.testing.start
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant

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
    suspend fun TestScope.synced(moves: EventMoves = EventMoves()): StoredEventRepository {
        val repository = started(moves)
        calendars.sync.refresh()
        return repository
    }

    /** Searching in the run of the app that is on, on the morning of 14 October, with its work in [work]. */
    fun searching(work: CoroutineContext = EmptyCoroutineContext): StoredEventSearch {
        val clock = DeviceClock(StoppedClock(Instant.parse("2026-10-14T06:00:00Z"))) { zone }
        return StoredEventSearch(calendars, clock, work)
    }

    /** One run of the app, with only what the device kept, and the [moves] its open pages kept. */
    fun TestScope.started(moves: EventMoves = EventMoves()): StoredEventRepository {
        calendars = start(device)
        return StoredEventRepository(calendars, DeviceClock(zone = { zone }), EmptyCoroutineContext, moves)
    }
}

private class StoppedClock(
    private val time: Instant,
) : Clock {
    override fun now(): Instant = time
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

internal fun number(value: Int) = JsonPrimitive(value)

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

/** The draft the form starts an edit of this occurrence with. */
internal fun EventDetails.draft(): EventDraft =
    EventDraft(
        key = occurrence.key,
        calendar = occurrence.calendar,
        title = occurrence.title,
        time = occurrence.time,
        place = occurrence.place.orEmpty(),
        repeat = repeat,
        reminders = reminders,
        people = people.filterNot { it.organizer || it.me }.map { it.person },
    )

/** Saves what [edit] makes of the draft of [occurrence]. */
internal suspend fun StoredEventRepository.edit(
    occurrence: Occurrence,
    scope: SeriesScope = SeriesScope.All,
    edit: (EventDraft) -> EventDraft,
): ChangeResult = save(edit(details(occurrence.key).draft()), scope)

/** Every `CalendarEvent/set` the server got, as its arguments. */
internal fun EventsDevice.recordSets(): List<JsonObject> {
    val sets = mutableListOf<JsonObject>()
    device.alex.methodError = { method, arguments ->
        if (method == "CalendarEvent/set") sets += arguments
        null
    }
    return sets
}

internal fun JsonObject.telling(): Boolean = this["sendSchedulingMessages"] == flag(true)

/** The patch of the one event a set updates. */
internal fun JsonObject.patch(): JsonObject =
    getValue("update")
        .jsonObject.values
        .single()
        .jsonObject

internal fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.content

/** October's [day] at [hour]:[minute]. */
internal fun at(
    day: Int,
    hour: Int,
    minute: Int = 0,
) = LocalDateTime(2026, 10, day, hour, minute)

internal fun hour(
    day: Int,
    hour: Int,
    minute: Int = 0,
) = EventTime(at(day, hour, minute), at(day, hour + 1, minute))

/** Gives [date] of the series [id] these [changes], as another device would. */
internal fun FakeAccount.changeDate(
    id: String,
    date: String,
    changes: JsonObject,
) {
    val event = events.getValue(id)
    val dates = (event["recurrenceOverrides"] as? JsonObject).orEmpty() + (date to changes)
    putEvent(checkNotNull(JsonObject(event + ("recurrenceOverrides" to JsonObject(dates))).asStored()), id)
}
