package com.otusfoss.calendar.core.events.data

import com.otusfoss.core.jmap.calendars.CalendarEvent
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class EventSpanTest {
    @Test
    fun aDateNamedFarPastAnyCalendarDoesNotBoundASeries() {
        val start = "start" to text("2026-10-14T09:00:00")
        val far = "+999999999-12-31T23:00:00" to JsonObject(emptyMap())
        val event =
            CalendarEvent(
                JsonObject(mapOf(start, "duration" to text("P1D"), "recurrenceOverrides" to JsonObject(mapOf(far)))),
            )

        assertEquals(LocalDate(2026, 10, 15), event.span()?.last)
    }
}
