package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.formatEventDays
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle

/** The rows for when and where [event] is. One without a place, or without times, has no row for it. */
internal fun DateFormatter.whenAndWhere(event: Occurrence): List<DetailLine> =
    listOfNotNull(
        textLine("Date", formatEventDays(event.time)),
        if (event.time.allDay) null else textLine("Time", formatTimes(event.time)),
        event.place?.takeIf { it.isNotBlank() }?.let { textLine("Location", it) },
    )

/** A value that wraps, so a long address can be read in full. */
internal fun textLine(
    label: String,
    value: String,
): DetailLine = DetailLine(label) { Text(value, Modifier.fillMaxWidth(), style = panelTextStyle()) }
