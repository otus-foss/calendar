package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.files.PRODUCT_ID
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarEvent

/**
 * [calendar] with its [events] as an iCalendar file (RFC 5545), which follows the draft "JSCalendar:
 * Converting from and to iCalendar". It has no `METHOD`, so no app takes it for an invitation.
 */
internal fun calendarFileText(
    calendar: Calendar,
    events: List<CalendarEvent>,
    context: ExportContext,
): String {
    // The events come first, since only they tell which time zones the file needs.
    val written = CalendarText().apply { events.forEach { event(it, context) } }
    return CalendarText()
        .apply {
            component("VCALENDAR") {
                value("VERSION", "2.0")
                value("PRODID", PRODUCT_ID)
                text("NAME", calendar.name)
                // The name most apps read.
                text("X-WR-CALNAME", calendar.name)
                color(calendar.color)
                context.zones.writeTo(this)
                append(written)
            }
        }.toString()
}
