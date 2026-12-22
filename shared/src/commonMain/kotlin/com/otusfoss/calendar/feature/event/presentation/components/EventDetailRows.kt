package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.presentation.formatEventDays
import com.otusfoss.calendar.core.events.presentation.formatReminders
import com.otusfoss.calendar.core.events.presentation.formatRepeat
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.designsystem.shared.rows.components.DetailRows
import com.otusfoss.core.designsystem.shared.rows.components.RowDensity
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/**
 * The rows of an event: date, time, and location where it has them, then repeat and reminder. Those
 * two are buttons while [onRepeat] and [onReminder] are given, and plain text for an event the
 * user cannot change.
 */
@Composable
internal fun EventDetailRows(
    details: EventDetails,
    onRepeat: (() -> Unit)?,
    onReminder: (() -> Unit)?,
) {
    val dates = LocalDateFormatter.current
    val time = details.occurrence.time
    val place = details.occurrence.place?.takeIf { it.isNotBlank() }
    DetailRows(
        listOfNotNull(
            textLine("Date", dates.formatEventDays(time)),
            if (time.allDay) null else textLine("Time", formatTimes(time)),
            place?.let { textLine("Location", it) },
            choiceLine("Repeat", dates.formatRepeat(details.repeat), onRepeat),
            choiceLine("Reminder", formatReminders(details.reminders), onReminder),
        ),
        density = RowDensity.Regular,
    )
}

/** A value that wraps, so a long address can be read in full. */
private fun textLine(
    label: String,
    value: String,
) = DetailLine(label) { Text(value, Modifier.fillMaxWidth(), style = panelTextStyle()) }

private fun choiceLine(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
): DetailLine {
    if (onClick == null) return textLine(label, value)
    return DetailLine(label) { ValueButton(value, "$label, $value", onClick) }
}
