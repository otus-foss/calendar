package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import com.otusfoss.calendar.core.events.presentation.formatReminders
import com.otusfoss.calendar.core.events.presentation.formatRepeat
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.calendar.feature.event.presentation.EventForm
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.shared.forms.elements.FormField
import com.otusfoss.core.designsystem.shared.forms.elements.FormRow
import com.otusfoss.core.designsystem.shared.forms.elements.FormRowStyle
import com.otusfoss.core.designsystem.shared.forms.elements.FormSwitchRow
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/**
 * The fields of the form. A new event starts in its title, Next goes on to the location, and Done
 * closes the keyboard. The time row folds away while the event is all day.
 */
@Composable
internal fun EventFormRows(
    state: EventFormState,
    form: EventForm,
    pick: (FormPick) -> Unit,
) {
    val dates = LocalDateFormatter.current
    val titleFocus = remember { FocusRequester() }
    val placeFocus = remember { FocusRequester() }
    Column {
        FormField(
            "Title",
            form.title,
            { title -> state.edit { copy(title = title) } },
            Modifier.focusRequester(titleFocus).focusProperties { next = placeFocus },
            style = FormRowStyle.Regular,
        )
        if (state.key == null) FocusOnce(titleFocus)
        FormSwitchRow("All day", form.allDay, state::setAllDay, style = FormRowStyle.Regular)
        DateRow(form, state, pick)
        Collapsible(!form.allDay) { TimeRow(form, pick) }
        FormField(
            "Location",
            form.place,
            { place -> state.edit { copy(place = place) } },
            Modifier.focusRequester(placeFocus),
            style = FormRowStyle.Regular,
            imeAction = ImeAction.Done,
        )
        val rule = dates.formatRepeat(form.repeat)
        FormRow("Repeat", style = FormRowStyle.Regular) {
            ValueButton(rule, "Repeat, $rule", { pick(FormPick.Repeat) })
        }
        val reminder = formatReminders(form.reminders)
        FormRow("Reminder", style = FormRowStyle.Regular, divided = false) {
            ValueButton(reminder, "Reminder, $reminder", { pick(FormPick.Reminder) })
        }
    }
}

@Composable
private fun FocusOnce(focus: FocusRequester) {
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focused) return@LaunchedEffect
        focused = true
        focus.requestFocus()
    }
}

@Composable
private fun DateRow(
    form: EventForm,
    state: EventFormState,
    pick: (FormPick) -> Unit,
) {
    val dates = LocalDateFormatter.current
    val spans = form.showsEndDate
    val withYear = form.first.year != state.today.year || form.last.year != state.today.year
    // Two dates share the row, so each takes the short form.
    val first = if (spans) dates.formatShortDay(form.first) else dates.formatLongDay(form.first, withYear)
    val last = dates.formatShortDay(form.last)
    val startName = if (spans) "Start date" else "Date"
    RangeRow(
        "Date",
        Choice(first, "$startName, ${dates.formatLongDay(form.first, withYear)}") { pick(FormPick.FirstDay) },
        Choice(last, "End date, ${dates.formatLongDay(form.last, withYear)}") { pick(FormPick.LastDay) },
        spans,
    )
}

@Composable
private fun TimeRow(
    form: EventForm,
    pick: (FormPick) -> Unit,
) {
    val from = paddedClockTime(form.from)
    val to = paddedClockTime(form.to)
    RangeRow(
        "Time",
        Choice(from, "Start time, $from") { pick(FormPick.From) },
        Choice(to, "End time, $to") { pick(FormPick.To) },
    )
}

private class Choice(
    val value: String,
    val description: String,
    val pick: () -> Unit,
)

/** A start and an end side by side; the end slides in where there is one to show. */
@Composable
private fun RangeRow(
    label: String,
    start: Choice,
    end: Choice,
    showsEnd: Boolean = true,
) {
    val style = FormRowStyle.Regular
    FormRow(label, style = style) {
        ValueButton(
            start.value,
            start.description,
            start.pick,
            Modifier.weight(1f, fill = false).animateContentSize(motionTween()),
        )
        AnimatedVisibility(
            showsEnd,
            Modifier.weight(1f, fill = false),
            enter = expandHorizontally(motionTween()) + fadeIn(motionTween()),
            exit = shrinkHorizontally(motionTween()) + fadeOut(motionTween()),
        ) {
            // The gap before "to" is the row's own.
            Row(
                horizontalArrangement = Arrangement.spacedBy(style.labelGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("to", style = panelTextStyle())
                ValueButton(end.value, end.description, end.pick)
            }
        }
    }
}
