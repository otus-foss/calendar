package com.otusfoss.calendar.app

import com.otusfoss.calendar.app.pages.pageFromSchedule
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalendarNavigationTest {
    private var shown: CalendarPage? = null
    private val forgotten = mutableListOf<CalendarPage>()
    private val picked = mutableListOf<OccurrenceKey>()
    private val navigation = CalendarNavigation({ shown = it }, { forgotten += it }, { picked += it }, openSidebar = {})

    @Test
    fun backFromEveryPageLeadsToTheOneItOpenedFrom() {
        parents.forEach { (page, parent) ->
            navigation.back(page)
            assertEquals(parent, shown, "$page")
        }
    }

    @Test
    fun backFromTheScheduleStaysThere() {
        navigation.back(CalendarPage.Schedule)
        assertNull(shown)
        assertEquals(emptyList(), forgotten)
    }

    @Test
    fun aClosedPageStartsOverAndASidebarDestinationKeepsItsState() {
        navigation.back(CalendarPage.Invitations)
        navigation.back(CalendarPage.Settings)
        assertEquals(emptyList(), forgotten)
        navigation.back(CalendarPage.Accounts)
        navigation.back(CalendarPage.Event(occurrenceKey))
        assertEquals(listOf(CalendarPage.Accounts, CalendarPage.Event(occurrenceKey)), forgotten)
    }

    @Test
    fun anEventFromAListIsPickedAndThePagesOverItKeepIt() {
        val event = CalendarPage.Event(recurringKey)

        navigation.go(event)
        navigation.go(CalendarPage.EventForm(EventFormTarget.Change(recurringKey), parent = event))
        navigation.go(CalendarPage.InvitePeople(recurringKey, parent = event))
        assertEquals(listOf(recurringKey), picked)

        navigation.go(CalendarPage.Event(occurrenceKey, parent = event))
        navigation.go(CalendarPage.EventForm(EventFormTarget.Change(recurringKey)))
        navigation.go(CalendarPage.EventForm(EventFormTarget.New()))
        assertEquals(listOf(recurringKey, occurrenceKey, recurringKey), picked)
    }

    @Test
    fun eachPageBelongsToTheSidebarDestinationItWasOpenedUnder() {
        assertEquals(CalendarPage.Schedule, CalendarPage.Schedule.destination)
        assertEquals(CalendarPage.Invitations, CalendarPage.Invitations.destination)
        assertEquals(CalendarPage.Settings, CalendarPage.Theme.destination)
        assertEquals(CalendarPage.Settings, CalendarPage.Calendar(calendarKey).destination)
        assertEquals(CalendarPage.Invitations, CalendarPage.Invitation(eventKey).destination)
        assertEquals(CalendarPage.Schedule, CalendarPage.InvitePeople(occurrenceKey).destination)
    }

    @Test
    fun anEventThatWaitsForAnAnswerOpensAsItsInvitation() {
        val time = EventTime(LocalDateTime(2026, 10, 14, 9, 30), LocalDateTime(2026, 10, 14, 10, 15))
        val event = Occurrence(occurrenceKey, calendarKey, "Poster design review", time, color = null)

        assertEquals(CalendarPage.Event(occurrenceKey), event.pageFromSchedule())
        assertEquals(
            CalendarPage.Invitation(eventKey, CalendarPage.Schedule),
            event.copy(awaitsAnswer = true).pageFromSchedule(),
        )
    }

    @Test
    fun depthCountsTheStepsBackToTheSchedule() {
        assertEquals(0, CalendarPage.Schedule.depth)
        assertEquals(1, CalendarPage.Settings.depth)
        assertEquals(3, CalendarPage.Theme.depth)
        assertEquals(2, CalendarPage.InvitePeople(occurrenceKey).depth)
    }

    @Test
    fun anEventOpenedFromOutsideLiesOverTheOpenPage() {
        val form = CalendarPage.EventForm(EventFormTarget.New())

        assertEquals(CalendarPage.Event(recurringKey, CalendarPage.Theme), CalendarPage.Theme.withEvent(recurringKey))
        assertEquals(CalendarPage.Event(recurringKey, form), form.withEvent(recurringKey))
    }

    @Test
    fun anEventOpenedFromOutsideReplacesTheOpenEvent() {
        val open = CalendarPage.Event(occurrenceKey, CalendarPage.Invitations)

        assertEquals(CalendarPage.Event(recurringKey, CalendarPage.Invitations), open.withEvent(recurringKey))
        assertEquals(open, open.withEvent(occurrenceKey))
    }

    private val parents: Map<CalendarPage, CalendarPage> =
        mapOf(
            CalendarPage.Invitations to CalendarPage.Schedule,
            CalendarPage.Settings to CalendarPage.Schedule,
            CalendarPage.Accounts to CalendarPage.Settings,
            CalendarPage.Appearance to CalendarPage.Settings,
            CalendarPage.Theme to CalendarPage.Appearance,
            CalendarPage.Calendars to CalendarPage.Settings,
            CalendarPage.Calendar(calendarKey) to CalendarPage.Calendars,
            CalendarPage.Event(occurrenceKey) to CalendarPage.Schedule,
            CalendarPage.EventForm(EventFormTarget.New()) to CalendarPage.Schedule,
            CalendarPage.Invitation(eventKey) to CalendarPage.Invitations,
            CalendarPage.InvitePeople(occurrenceKey) to CalendarPage.Event(occurrenceKey),
        )
}
