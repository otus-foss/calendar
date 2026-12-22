package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.events.domain.SeriesScope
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

    /** Whether the rule is still the opened one, moved along with the start to its weekday. */
    private val ruleFollows: Boolean get() = form.repeat == opened.movedTo(form.first).repeat

    /** The rule belongs to the series, one event cannot move calendars, and keeps no reminder of its own. */
    fun fitsOneEvent(): Boolean = ruleFollows && form.calendar == opened.calendar && form.reminders == opened.reminders

    /**
     * The draft with [change] applied. A rule that only follows the start is taken from the opened
     * one again, so a weekday the date passed through does not stay in it.
     */
    fun edited(change: EventForm.() -> EventForm): FormDraft {
        val next = form.change()
        val moved = ruleFollows && next.first != form.first
        return copy(form = if (moved) next.copy(repeat = opened.movedTo(next.first).repeat) else next)
    }

    /**
     * The draft in one of the [writable] calendars: its own while that is among them, else the
     * [fallback]. Where the user had not picked a calendar, taking it is no change of theirs.
     */
    fun inOneOf(
        writable: List<CalendarKey>,
        fallback: CalendarKey?,
    ): FormDraft {
        if (form.calendar in writable || fallback == null) return this
        val untouched = form.calendar == opened.calendar
        return copy(
            form = form.copy(calendar = fallback),
            opened = if (untouched) opened.copy(calendar = fallback) else opened,
        )
    }

    /** What to save: the form's changes over the event as it is [stored] now, or the form alone. */
    fun eventDraft(
        key: OccurrenceKey?,
        picked: CalendarKey,
        stored: EventDetails?,
        scope: SeriesScope,
    ): EventDraft {
        val title = form.title.trim()
        val place = form.place.trim()
        val before =
            stored?.toDraft()
                ?: return EventDraft(key, picked, title, form.time, place, form.repeat, form.reminders)
        return before.copy(
            calendar = if (form.calendar == opened.calendar) before.calendar else picked,
            title = if (form.title == opened.title) before.title else title,
            time = if (form.time == opened.time) before.time else form.time,
            place = if (form.place == opened.place) before.place else place,
            // One event keeps the series' rule, also after its day moved.
            repeat = if (scope == SeriesScope.This || form.repeat == opened.repeat) before.repeat else form.repeat,
            reminders = if (form.reminders == opened.reminders) before.reminders else form.reminders,
        )
    }

    /** The draft as text, which survives the screen turning and the process ending. */
    fun encoded(): List<String> = listOf(repeats.toString()) + form.encoded() + opened.encoded()

    companion object {
        fun starting(
            form: EventForm,
            repeats: Boolean = false,
        ): FormDraft = FormDraft(form, form, repeats)

        fun editing(details: EventDetails): FormDraft = starting(EventForm.of(details), details.occurrence.repeats)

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
    val text = parts.drop(1).iterator()
    return Repeat.Custom(
        every = text.next().toInt(),
        unit = RepeatUnit.valueOf(text.next()),
        until = text.next().takeUnless { it == "-" }?.let(LocalDate::parse),
        times = text.next().toIntOrNull(),
    )
}
