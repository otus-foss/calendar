package com.otusfoss.calendar.core.events.presentation.components

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.formatEventDays
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine

/** The rows for when and where [event] is. One without a place, or without times, has no row for it. */
internal fun DateFormatter.whenAndWhere(event: Occurrence): List<DetailLine> =
    listOfNotNull(
        DetailLine("Date", formatEventDays(event.time)),
        if (event.time.allDay) null else DetailLine("Time", formatTimes(event.time)),
        event.place?.takeIf { it.isNotBlank() }?.let { DetailLine("Location", it) },
    )
