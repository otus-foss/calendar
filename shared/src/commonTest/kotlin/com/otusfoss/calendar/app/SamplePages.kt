package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDateTime

private val account = AccountKey("alex@studio.test", "studio")

internal val calendarKey = CalendarKey(account, "work")
internal val eventKey = EventKey(account, "review")
internal val occurrenceKey = OccurrenceKey(eventKey)

/** One occurrence of a series. */
internal val recurringKey = OccurrenceKey(eventKey, "2026-10-14T09:30:00")

/** Every page without arguments, then each keyed page as it can be opened. */
internal val samplePages: List<CalendarPage> =
    CalendarPage.fixed +
        listOf(
            CalendarPage.Calendar(calendarKey),
            CalendarPage.Event(occurrenceKey),
            CalendarPage.Event(recurringKey, parent = CalendarPage.Invitations),
            CalendarPage.EventForm(EventFormTarget.New()),
            CalendarPage.EventForm(EventFormTarget.New(LocalDateTime(2026, 10, 14, 15, 30))),
            CalendarPage.EventForm(EventFormTarget.Change(recurringKey), CalendarPage.Event(recurringKey)),
            CalendarPage.Invitation(eventKey),
            CalendarPage.Invitation(eventKey, parent = CalendarPage.Schedule),
            CalendarPage.InvitePeople(occurrenceKey),
            CalendarPage.InvitePeople(
                recurringKey,
                CalendarPage.Event(recurringKey, CalendarPage.Invitation(eventKey)),
            ),
        )
