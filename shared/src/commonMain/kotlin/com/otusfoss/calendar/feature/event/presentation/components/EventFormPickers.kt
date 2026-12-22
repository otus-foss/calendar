package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.presentation.components.CalendarPickSheet
import com.otusfoss.calendar.core.events.presentation.components.ReminderSheet
import com.otusfoss.calendar.core.events.presentation.components.RepeatSheet
import com.otusfoss.calendar.feature.event.presentation.EventForm
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.calendar.month.components.DateSheet
import com.otusfoss.core.designsystem.calendar.month.elements.CalendarDates
import com.otusfoss.core.designsystem.shared.dates.components.TimeWheelPicker
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The sheet or picker the form has open for [pick]. */
@Composable
internal fun EventFormPickers(
    pick: FormPick?,
    state: EventFormState,
    form: EventForm,
    close: () -> Unit,
) {
    when (pick) {
        null -> Unit
        FormPick.Calendar -> CalendarPicker(state, form, close)
        FormPick.FirstDay -> FirstDayPicker(state, form, close)
        FormPick.LastDay -> DayPicker("Ends on", state.today, form.last, close) { state.edit { endingOn(it) } }
        FormPick.From -> ClockPicker("Starts at", "Set start time", form.from, close) { state.edit { startingAt(it) } }
        FormPick.To -> ClockPicker("Ends at", "Set end time", form.to, close) { state.edit { endingAt(it) } }
        FormPick.Repeat -> RepeatSheet(form.repeat, form.first, { state.edit { copy(repeat = it) } }, close)
        FormPick.Reminder -> ReminderSheet(form.reminders, { state.edit { withReminders(it) } }, close)
    }
}

@Composable
private fun CalendarPicker(
    state: EventFormState,
    form: EventForm,
    close: () -> Unit,
) {
    val selected = form.calendar ?: return
    CalendarPickSheet("Calendar", state.choices, selected, { state.edit { copy(calendar = it) } }, close)
}

@Composable
private fun FirstDayPicker(
    state: EventFormState,
    form: EventForm,
    close: () -> Unit,
) {
    val title = if (form.showsEndDate) "Starts on" else "Date"
    DayPicker(title, state.today, form.first, close) { state.edit { movedTo(it) } }
}

@Composable
private fun DayPicker(
    title: String,
    today: LocalDate,
    day: LocalDate,
    close: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val dates = CalendarDates(today, day..day, firstDayOfWeek(), LocalDateFormatter.current)
    DateSheet(
        dates,
        close,
        {
            onPick(it)
            close()
        },
        title,
    )
}

@Composable
private fun ClockPicker(
    title: String,
    confirm: String,
    time: LocalTime,
    close: () -> Unit,
    onPick: (LocalTime) -> Unit,
) {
    TimeWheelPicker(title, time, WHOLE_DAY, confirm, close) {
        onPick(it)
        close()
    }
}

private val WHOLE_DAY = LocalTime(0, 0)..LocalTime(LAST_HOUR, LAST_MINUTE)

private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59
