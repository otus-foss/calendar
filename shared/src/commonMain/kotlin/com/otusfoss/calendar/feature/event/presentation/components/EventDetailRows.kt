package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.presentation.components.textLine
import com.otusfoss.calendar.core.events.presentation.components.whenAndWhere
import com.otusfoss.calendar.core.events.presentation.formatReminders
import com.otusfoss.calendar.core.events.presentation.formatRepeat
import com.otusfoss.core.designsystem.shared.rows.components.DetailLine
import com.otusfoss.core.designsystem.shared.rows.components.DetailRows
import com.otusfoss.core.designsystem.shared.rows.components.RowDensity
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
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
    DetailRows(
        dates.whenAndWhere(details.occurrence) +
            choiceLine("Repeat", dates.formatRepeat(details.repeat), onRepeat) +
            choiceLine("Reminder", formatReminders(details.reminders), onReminder),
        density = RowDensity.Regular,
    )
}

private fun choiceLine(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
): DetailLine {
    if (onClick == null) return textLine(label, value)
    return DetailLine(label) { ValueButton(value, "$label, $value", onClick) }
}
