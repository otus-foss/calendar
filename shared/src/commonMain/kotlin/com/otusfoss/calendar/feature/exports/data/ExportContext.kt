package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.core.jmap.calendars.Calendar
import kotlin.time.Instant

/** What all events of one file share. */
internal class ExportContext(
    /** The calendars of the account, whose default alerts its events can use. */
    val calendars: List<Calendar>,
    /** Where the user gets reminders by email. */
    val address: String?,
    val now: Instant,
) {
    val zones = UsedZones()
}
