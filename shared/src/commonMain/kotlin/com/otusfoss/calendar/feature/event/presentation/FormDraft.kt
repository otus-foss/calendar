package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.readCalendar
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.events.domain.toDraft
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlin.time.Duration

/** The form being filled in, with what it started from. */
internal data class FormDraft(
    val form: EventForm,
    val opened: EventForm,
    /** Whether the event was one date of a series as the form opened. */
    val repeats: Boolean = false,
    /** The custom rule of the event as it was written, see [EventDetails.rule]. */
    val rule: String? = null,
) {
    val changed: Boolean get() = form.copy(reminderPicked = false) != opened.copy(reminderPicked = false)

    /** Whether the rule is still the opened one, moved along with the start to its weekday. */
    private val ruleFollows: Boolean get() = form.repeat == openedRuleOn(form.first)

    /** Whether the reminder, which is the user's own, is all that changed. */
    private val onlyReminders: Boolean
        get() = changed && !copy(form = form.copy(reminders = opened.reminders)).changed

    /**
     * Which events of the series the change may be for. With [guests], a reminder alone never splits
     * it: the split would invite them anew for something that is the organizer's own.
     */
    fun scopeQuestion(guests: Boolean): FormQuestion.Scope =
        FormQuestion.Scope(fitsOneEvent(), following = !(guests && onlyReminders))

    /** Whether a series made again from the form would lose its custom rule, which holds only from its date. */
    val losesRule: Boolean
        get() = form.repeat is Repeat.Custom && (rule == null || form.time.start != opened.time.start)

    /** Whether [found] is another date than the opened one: its series was ended, which keeps only the first. */
    fun wentWithSeries(found: EventDetails): Boolean = repeats && found.otherDate

    /** The rule belongs to the series, one event cannot move calendars, and keeps no reminder of its own. */
    fun fitsOneEvent(): Boolean = ruleFollows && form.calendar == opened.calendar && form.reminders == opened.reminders

    /**
     * The draft with [change] applied. A rule that only follows the start is taken from the opened
     * one again: a series moves as a whole, so each of its weekdays moves by the same days.
     */
    fun edited(change: EventForm.() -> EventForm): FormDraft {
        val next = form.change()
        val moved = ruleFollows && next.first != form.first
        return copy(form = if (moved) next.copy(repeat = openedRuleOn(next.first)) else next)
    }

    private fun openedRuleOn(day: LocalDate): Repeat = opened.repeat.shifted(opened.first.daysUntil(day))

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
    ): EventDraft {
        val title = form.title.trim()
        val place = form.place.trim()
        val now =
            stored?.toDraft()
                ?: return EventDraft(key, picked, title, form.time, place, form.repeat, form.reminders)
        return now.copy(
            calendar = if (form.calendar == opened.calendar) now.calendar else picked,
            title = if (form.title == opened.title) now.title else title,
            time = if (form.time == opened.time) now.time else form.time,
            place = if (form.place == opened.place) now.place else place,
            // A rule that only followed the day is saved as it was: the series and its exceptions move with the time.
            repeat = if (ruleFollows) now.repeat else form.repeat,
            reminders = if (form.reminders == opened.reminders) now.reminders else form.reminders,
        )
    }

    /**
     * The event made anew, for one deleted while its form was open. With [alone] other dates of
     * its series are still there, so a rule that only followed the day is left off.
     */
    fun remade(
        picked: CalendarKey,
        alone: Boolean,
    ): EventDraft {
        val kept = if (alone && ruleFollows) copy(form = form.copy(repeat = Repeat.Never)) else this
        val draft = kept.eventDraft(key = null, picked, stored = null)
        return draft.copy(rule = rule.takeIf { draft.repeat is Repeat.Custom && !losesRule })
    }

    /** The draft as text, which survives the screen turning and the process ending. */
    fun encoded(): List<String> = listOf(repeats.toString()) + form.encoded() + opened.encoded() + listOfNotNull(rule)

    companion object {
        fun starting(
            form: EventForm,
            repeats: Boolean = false,
            rule: String? = null,
        ): FormDraft = FormDraft(form, form, repeats, rule)

        fun editing(details: EventDetails): FormDraft =
            starting(EventForm.of(details), details.occurrence.repeats, details.rule)

        /** What [encoded] wrote; null for the empty list of a form that had not opened. */
        fun decoded(lines: List<String>): FormDraft? {
            if (lines.isEmpty()) return null
            val (form, opened) =
                lines
                    .drop(1)
                    .chunked(FIELDS)
                    .take(2)
                    .map(::decodedForm)
            return FormDraft(form, opened, lines.first().toBoolean(), lines.getOrNull(1 + 2 * FIELDS))
        }
    }
}

private const val FIELDS = 13

private fun Repeat.shifted(by: Int): Repeat {
    val week = DayOfWeek.entries

    fun Set<DayOfWeek>.later() = map { week[(it.ordinal + by).mod(week.size)] }.toSet()
    return when (this) {
        is Repeat.Weekly -> Repeat.Weekly(days.later())
        is Repeat.Custom -> copy(days = days.later())
        else -> this
    }
}

/** What a form without a calendar writes in the calendar's place. */
private val NoCalendar = CalendarKey(AccountKey("", ""), "")

private fun EventForm.encoded(): List<String> =
    (calendar ?: NoCalendar).saved() +
        listOf(
            first.toString(),
            from.toString(),
            to.toString(),
            last.toString(),
            title,
            allDay.toString(),
            place,
            repeat.encoded(),
            reminders.encoded(),
            reminderPicked.toString(),
        )

/** Reads the fields in the order [encoded] writes them. */
private fun decodedForm(fields: List<String>): EventForm {
    val text = fields.iterator()
    return EventForm(
        calendar = text.readCalendar().takeUnless { it == NoCalendar },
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

internal fun List<Duration>.encoded(): String = joinToString(",") { it.toIsoString() }

internal fun decodedReminders(text: String) = text.split(",").filter { it.isNotEmpty() }.map(Duration::parseIsoString)

internal fun Repeat.encoded(): String =
    when (this) {
        Repeat.Never -> {
            "never"
        }

        Repeat.Daily -> {
            "daily"
        }

        Repeat.Monthly -> {
            "monthly"
        }

        Repeat.Yearly -> {
            "yearly"
        }

        is Repeat.Weekly -> {
            "weekly " + days.joinToString(" ") { it.name }
        }

        is Repeat.Custom -> {
            val parts = listOf("custom", every, unit.name, until ?: "-", times ?: "-")
            (parts + days.map { it.name }).joinToString(" ")
        }
    }

internal fun decodedRepeat(text: String): Repeat {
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
        days = text.asSequence().map(DayOfWeek::valueOf).toSet(),
    )
}
