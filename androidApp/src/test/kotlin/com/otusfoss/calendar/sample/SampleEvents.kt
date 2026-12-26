package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

/** The events of the Figma designs, in October 2026. */
object SampleEvents {
    val coffee = event(14, "08:30", "09:00", "Coffee with Eli", "Café Lumen", SampleCalendars.personal)
    val standup = event(14, "09:30", "10:15", "Studio standup", "Studio 3", SampleCalendars.work)
    val walkthrough =
        event(14, "11:00", "12:00", "Exhibition walkthrough", "West Gallery, Room 2", SampleCalendars.gallery)
    val clientCall = event(14, "11:15", "11:55", "Client call", null, SampleCalendars.work)
    val lunch = event(14, "12:30", "13:30", "Lunch with Nina", "Bar Centrale", SampleCalendars.personal)
    val posterReview = event(14, "14:00", "15:30", "Poster design review", "Studio 3", SampleCalendars.work)
    val printShop = event(14, "16:00", "16:45", "Call with the print shop", null, SampleCalendars.work)
    val printFair = wholeDays(15, 16, "Print fair", SampleCalendars.gallery)
    val proofs = event(15, "11:00", "12:30", "Catalogue proofs", "Studio 3", SampleCalendars.work)
    val invoices = event(16, "10:30", "11:30", "Invoice hour", null, SampleCalendars.work)
    val opening = event(24, "18:00", "20:00", "Gallery opening", "West Gallery", SampleCalendars.personal)
    val hangPrints = event(30, "10:00", "11:30", "Hang the prints", "West Gallery, Room 1", SampleCalendars.gallery)
    val handover = event(30, "15:00", "15:30", "Gallery handover", null, SampleCalendars.gallery)

    /** Everything the designs show, with short fillers where they only draw a dot on a day. */
    val all: List<Occurrence> =
        listOf(
            coffee,
            standup,
            walkthrough,
            clientCall,
            lunch,
            posterReview,
            printShop,
            printFair,
            event(15, "09:30", "10:15", "Studio standup", "Studio 3", SampleCalendars.work),
            proofs,
            event(16, "09:30", "10:15", "Studio standup", "Studio 3", SampleCalendars.work),
            invoices,
            opening,
            hangPrints,
            handover,
        ) + fillers(SampleCalendars.work, 1, 5, 6, 7, 12, 13, 19, 21, 22, 28) +
            fillers(SampleCalendars.gallery, 2, 6, 9, 12, 21) +
            fillers(SampleCalendars.personal, 9, 18, 28)

    /** The same, where the user declined this week's poster review by itself. */
    val reviewDeclined: List<Occurrence> = all.map { if (it == posterReview) it.copy(declined = true) else it }

    fun day(day: Int) = LocalDate(2026, 10, day)

    fun event(
        day: Int,
        from: String,
        to: String,
        title: String,
        place: String?,
        calendar: UserCalendar,
    ): Occurrence =
        Occurrence(
            key = key("$day $from $title", calendar),
            calendar = calendar.key,
            title = title,
            time = EventTime(day(day).atTime(LocalTime.parse(from)), day(day).atTime(LocalTime.parse(to))),
            place = place,
            color = calendar.color,
        )

    private fun wholeDays(
        first: Int,
        last: Int,
        title: String,
        calendar: UserCalendar,
    ): Occurrence =
        Occurrence(
            key = key("$first $title", calendar),
            calendar = calendar.key,
            title = title,
            time = EventTime.wholeDays(day(first), day(last)),
            color = calendar.color,
        )

    private fun fillers(
        calendar: UserCalendar,
        vararg days: Int,
    ): List<Occurrence> = days.map { event(it, "17:00", "17:30", "${calendar.name} time", null, calendar) }

    private fun key(
        id: String,
        calendar: UserCalendar,
    ) = OccurrenceKey(EventKey(calendar.key.account, id))
}
