package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.presentation.spansDays
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The values of the event form, and the rules between them. [first] and [last] are the days the
 * form shows; an end at or before the start on one day means the next day. [from] and [to] stay
 * while the event is all day, so turning that off brings them back.
 */
data class EventForm(
    val calendar: CalendarKey?,
    val first: LocalDate,
    val from: LocalTime,
    val to: LocalTime,
    val last: LocalDate = first,
    val title: String = "",
    val allDay: Boolean = false,
    val place: String = "",
    val repeat: Repeat = Repeat.Never,
    val reminders: List<Duration> = emptyList(),
    /** Whether [reminders] are the event's own, rather than the default of a new event. */
    val reminderPicked: Boolean = false,
) {
    val time: EventTime
        get() = if (allDay) EventTime.wholeDays(first, last) else EventTime(first.atTime(from), endDay.atTime(to))

    /** Whether the form needs a second date for where the event ends. */
    val showsEndDate: Boolean get() = allDay || time.spansDays

    private val endDay: LocalDate get() = if (last == first && to <= from) first.plus(1, DateTimeUnit.DAY) else last

    /** Starts on [day] and keeps its length. A weekly rule follows to the new weekday. */
    fun movedTo(day: LocalDate): EventForm =
        copy(
            first = day,
            last = last.plus(first.daysUntil(day), DateTimeUnit.DAY),
            repeat = repeat.moved(first.dayOfWeek, day.dayOfWeek),
        )

    /** Ends on [day]; a day before the start moves the start there too. */
    fun endingOn(day: LocalDate): EventForm = (if (day < first) movedTo(day) else this).copy(last = day).onItsLastDay()

    /** Starts at [time] and keeps its length, so the end moves along. */
    fun startingAt(time: LocalTime): EventForm {
        val length = endDay.atTime(to).instant() - first.atTime(from).instant()
        val start = first.atTime(time)
        return between(start, start.after(length))
    }

    /** Ends at [time]: on the end date where the form shows one, else on the first day or the next. */
    fun endingAt(time: LocalTime): EventForm =
        if (showsEndDate) copy(to = time) else copy(last = first, to = time).onItsLastDay()

    /** Turns all day [on] or off. A new event keeps the default reminder only while it has a time. */
    fun withAllDay(
        on: Boolean,
        defaultReminder: Duration?,
    ): EventForm {
        val kept = if (reminderPicked) reminders else listOfNotNull(defaultReminder.takeUnless { on })
        return copy(allDay = on, last = lastDayWith(on), reminders = kept)
    }

    fun withReminders(picked: List<Duration>): EventForm = copy(reminders = picked, reminderPicked = true)

    /**
     * An end at midnight does not touch the day that begins then, so all day stops a day before it,
     * and turning all day off goes on to that midnight again.
     */
    private fun lastDayWith(allDayOn: Boolean): LocalDate =
        when {
            allDayOn == allDay -> last
            allDayOn -> if (showsEndDate) time.lastDay else last
            to == MIDNIGHT && last > first -> last.plus(1, DateTimeUnit.DAY)
            else -> last
        }

    /** With [last] on the day a timed event really ends, so the form never shows another. */
    private fun onItsLastDay(): EventForm = if (allDay) this else time.let { between(it.start, it.end) }

    private fun between(
        start: LocalDateTime,
        end: LocalDateTime,
    ): EventForm {
        val spans = EventTime(start, end).spansDays
        return copy(first = start.date, from = start.time, last = if (spans) end.date else start.date, to = end.time)
    }

    companion object {
        /** [length] after [start] on the clock the form shows. */
        fun later(
            start: LocalDateTime,
            length: Duration,
        ): LocalDateTime = start.after(length)

        /** A new event from [start], half an hour long. */
        fun new(
            start: LocalDateTime,
            calendar: CalendarKey?,
            reminder: Duration?,
        ): EventForm =
            EventForm(calendar, start.date, start.time, start.time, reminders = listOfNotNull(reminder))
                .between(start, start.after(NEW_LENGTH))

        /** An event as it is, to change it. */
        fun of(details: EventDetails): EventForm {
            val event = details.occurrence
            val time = event.time
            val first = time.start.date
            val whole =
                EventForm(
                    calendar = event.calendar,
                    first = first,
                    from = ALL_DAY_FROM,
                    to = ALL_DAY_TO,
                    last = time.lastDay,
                    title = event.title,
                    allDay = time.allDay,
                    place = event.place.orEmpty(),
                    repeat = details.repeat,
                    reminders = details.reminders,
                    reminderPicked = true,
                )
            val last = if (time.spansDays) time.end.date else first
            return if (time.allDay) whole else whole.copy(from = time.start.time, to = time.end.time, last = last)
        }
    }
}

/** A weekly rule always holds the weekday the event starts on. */
private fun Repeat.moved(
    from: DayOfWeek,
    to: DayOfWeek,
): Repeat =
    when {
        this !is Repeat.Weekly || from == to -> this
        days == setOf(from) -> Repeat.Weekly(setOf(to))
        else -> Repeat.Weekly(days + to)
    }

private fun LocalDateTime.instant() = toInstant(TimeZone.UTC)

/** Clock arithmetic as the form shows it, without a zone's skipped or doubled hours. */
private fun LocalDateTime.after(length: Duration): LocalDateTime = (instant() + length).toLocalDateTime(TimeZone.UTC)

private val NEW_LENGTH = 30.minutes
private val MIDNIGHT = LocalTime(0, 0)

/** The times an all-day event gets when its all day is turned off. */
private val ALL_DAY_FROM = LocalTime(ALL_DAY_HOUR, 0)
private val ALL_DAY_TO = LocalTime(ALL_DAY_HOUR, ALL_DAY_END_MINUTE)

private const val ALL_DAY_HOUR = 9
private const val ALL_DAY_END_MINUTE = 30
