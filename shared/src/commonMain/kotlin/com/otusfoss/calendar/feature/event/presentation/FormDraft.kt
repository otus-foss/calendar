package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.time.Duration

/** The form being filled in, with what it started from. */
internal data class FormDraft(
    val form: EventForm,
    val opened: EventForm,
    /** Whether the event belongs to a series, so saving asks which of its events the change is for. */
    val repeats: Boolean = false,
) {
    val changed: Boolean get() = form.copy(reminderPicked = false) != opened.copy(reminderPicked = false)

    /** The draft as text, which survives the screen turning and the process ending. */
    fun encoded(): List<String> = listOf(repeats.toString()) + form.encoded() + opened.encoded()

    companion object {
        fun starting(
            form: EventForm,
            repeats: Boolean = false,
        ): FormDraft = FormDraft(form, form, repeats)

        /** What [encoded] wrote; null for the empty list of a form that had not opened. */
        fun decoded(lines: List<String>): FormDraft? {
            if (lines.isEmpty()) return null
            val (form, opened) = lines.drop(1).chunked(FIELDS).map(::decodedForm)
            return FormDraft(form, opened, lines.first().toBoolean())
        }
    }
}

private const val FIELDS = 13

private fun EventForm.encoded(): List<String> =
    listOf(
        calendar?.account?.loginId.orEmpty(),
        calendar?.account?.accountId.orEmpty(),
        calendar?.id.orEmpty(),
        first.toString(),
        from.toString(),
        to.toString(),
        last.toString(),
        title,
        allDay.toString(),
        place,
        repeat.encoded(),
        reminders.joinToString(",") { it.toIsoString() },
        reminderPicked.toString(),
    )

/** Reads the fields in the order [encoded] writes them. */
private fun decodedForm(fields: List<String>): EventForm {
    val text = fields.iterator()
    return EventForm(
        calendar = decodedKey(login = text.next(), account = text.next(), id = text.next()),
        first = LocalDate.parse(text.next()),
        from = LocalTime.parse(text.next()),
        to = LocalTime.parse(text.next()),
        last = LocalDate.parse(text.next()),
        title = text.next(),
        allDay = text.next().toBoolean(),
        place = text.next(),
        repeat = decodedRepeat(text.next()),
        reminders = decodedReminders(text.next()),
        reminderPicked = text.next().toBoolean(),
    )
}

private fun decodedKey(
    login: String,
    account: String,
    id: String,
): CalendarKey? = CalendarKey(AccountKey(login, account), id).takeUnless { id.isEmpty() }

private fun decodedReminders(text: String) = text.split(",").filter { it.isNotEmpty() }.map(Duration::parseIsoString)

private fun Repeat.encoded(): String =
    when (this) {
        Repeat.Never -> "never"
        Repeat.Daily -> "daily"
        Repeat.Monthly -> "monthly"
        Repeat.Yearly -> "yearly"
        is Repeat.Weekly -> "weekly " + days.joinToString(" ") { it.name }
        is Repeat.Custom -> listOf("custom", every, unit.name, until ?: "-", times ?: "-").joinToString(" ")
    }

private fun decodedRepeat(text: String): Repeat {
    val parts = text.split(" ")
    return when (parts.first()) {
        "daily" -> Repeat.Daily
        "monthly" -> Repeat.Monthly
        "yearly" -> Repeat.Yearly
        "weekly" -> Repeat.Weekly(parts.drop(1).map(DayOfWeek::valueOf).toSet())
        "custom" -> decodedCustom(parts)
        else -> Repeat.Never
    }
}

private fun decodedCustom(parts: List<String>): Repeat {
    val (every, unit, until, times) = parts.drop(1)
    return Repeat.Custom(
        every.toInt(),
        RepeatUnit.valueOf(unit),
        until.takeUnless { it == "-" }?.let(LocalDate::parse),
        times.toIntOrNull(),
    )
}
