package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.presentation.formatReminders
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Picks the reminder of an event: none, at its start, or a time before. [reminders] the app cannot
 * make, such as two of them, stand first under their own name and stay unless another row is
 * picked. Done runs [onPick] when the choice changed, with no reminders for None.
 */
@Composable
fun ReminderSheet(
    reminders: List<Duration>,
    onPick: (List<Duration>) -> Unit,
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        "Reminder",
        ChoiceOptions(if (reminders in OFFERED) OFFERED else listOf(reminders) + OFFERED, reminders),
        row = { ChoiceRow(formatReminders(it)) },
        onSelect = { picked -> if (picked != reminders) onPick(picked) },
        onDismiss = onDismiss,
        saveOnDone = SaveOnDone(),
        style = PickStyle.Check,
    )
}

private val OFFERED: List<List<Duration>> =
    listOf(emptyList<Duration>()) +
        listOf(Duration.ZERO, 5.minutes, 15.minutes, 30.minutes, 1.hours, 1.days).map(::listOf)
