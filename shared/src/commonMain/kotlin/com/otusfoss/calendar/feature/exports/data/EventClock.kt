package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** How the local times of an event are written: as dates, in UTC, in its time zone, or without one. */
internal class EventClock private constructor(
    private val days: Boolean,
    private val zone: String?,
) {
    /** The property [name] with [times], and the time zone they are in, which [zones] then writes too. */
    fun CalendarText.times(
        name: String,
        times: List<LocalDateTime>,
        zones: UsedZones,
    ) {
        if (zone != null && zone !in UTC) times.minOrNull()?.let { zones.use(zone, it.year) }
        value(
            name,
            times.joinToString(",", transform = ::written),
            Parameter("VALUE", "DATE".takeIf { days }),
            Parameter("TZID", zone.takeUnless { it in UTC }),
        )
    }

    /** The last moment of a series, which RFC 5545, section 3.3.10, wants in UTC for a time in a zone. */
    fun until(time: LocalDateTime): String =
        zone
            ?.let(::timeZoneOrNull)
            ?.let { time.toInstant(it).inUtc() }
            ?: written(time)

    private fun written(time: LocalDateTime): String =
        when {
            days -> DATE.format(time)
            zone in UTC -> time.basic() + "Z"
            else -> time.basic()
        }

    companion object {
        /** Of times in the time zone [id], or in the reader's own for null. */
        fun ofZone(id: String?) = EventClock(days = false, id)

        /**
         * Of the times of [event], as dates when [days] says so. The app shows whole days as plain
         * dates, also when the event names a time zone, and so do other apps with a date.
         */
        fun of(
            event: CalendarEvent,
            days: Boolean,
        ): EventClock = if (days) EventClock(days = true, zone = null) else ofZone(event.timeZone)
    }
}

/** Whether it lasts whole days and says so in a way dates can hold. */
internal val CalendarEvent.isWholeDays: Boolean
    get() {
        val midnight = json.text("start")?.toTimeOrNull()?.time == LocalTime(0, 0)
        return allDay && midnight && length?.wholeDays != false
    }

internal val CalendarEvent.length: EventLength? get() = json.text("duration")?.let(EventLength::parse)

internal fun Instant.inUtc(): String = toLocalDateTime(TimeZone.UTC).basic() + "Z"

/** As RFC 5545, section 3.3.5, writes it, such as `20261014T134000`. */
internal fun LocalDateTime.basic(): String = TIME.format(this)

private val UTC: Set<String?> = setOf("Etc/UTC", "UTC", "Etc/GMT", "GMT", "Etc/Zulu")
private val DATE =
    LocalDateTime.Format {
        year()
        monthNumber()
        day()
    }
private val TIME =
    LocalDateTime.Format {
        year()
        monthNumber()
        day()
        char('T')
        hour()
        minute()
        second()
    }
