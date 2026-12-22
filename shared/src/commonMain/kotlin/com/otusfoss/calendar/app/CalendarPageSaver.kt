package com.otusfoss.calendar.app

import androidx.compose.runtime.saveable.Saver
import com.otusfoss.calendar.core.calendars.domain.readCalendar
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.calendar.core.events.domain.readEvent
import com.otusfoss.calendar.core.events.domain.readOccurrence
import com.otusfoss.calendar.core.events.domain.saved
import kotlinx.datetime.LocalDateTime

/**
 * Saves the page as strings: its name, its arguments, then its parent the same way where the page
 * can be opened from more than one. [written] names every page in a `when` without `else`, so a
 * new page does not compile until it saves. An unknown name restores as the Schedule.
 */
internal val CalendarPageSaver: Saver<CalendarPage, List<String>> =
    Saver(save = { written(it) }, restore = { it.iterator().readPage() })

private fun written(page: CalendarPage): List<String> =
    when (page) {
        is CalendarPage.Fixed -> listOf(page.toString())
        is CalendarPage.Calendar -> listOf(CALENDAR) + page.key.saved()
        is CalendarPage.Event -> listOf(EVENT) + page.key.saved() + written(page.parent)
        is CalendarPage.EventForm -> written(page.target) + written(page.parent)
        is CalendarPage.Invitation -> listOf(INVITATION) + page.key.saved() + written(page.parent)
        is CalendarPage.InvitePeople -> listOf(INVITE_PEOPLE) + page.key.saved() + written(page.parent)
    }

private fun written(target: EventFormTarget): List<String> =
    when (target) {
        is EventFormTarget.New -> listOf(NEW_EVENT, target.start?.toString().orEmpty())
        is EventFormTarget.Change -> listOf(CHANGE_EVENT) + target.key.saved()
    }

private fun Iterator<String>.readPage(): CalendarPage =
    when (val name = next()) {
        CALENDAR -> CalendarPage.Calendar(readCalendar())
        EVENT -> CalendarPage.Event(readOccurrence(), readPage())
        NEW_EVENT -> CalendarPage.EventForm(EventFormTarget.New(readStart()), readPage())
        CHANGE_EVENT -> CalendarPage.EventForm(EventFormTarget.Change(readOccurrence()), readPage())
        INVITATION -> CalendarPage.Invitation(readEvent(), readPage())
        INVITE_PEOPLE -> CalendarPage.InvitePeople(readOccurrence(), readPage())
        else -> CalendarPage.fixed.firstOrNull { it.toString() == name } ?: CalendarPage.Schedule
    }

private fun Iterator<String>.readStart() = next().ifEmpty { null }?.let { LocalDateTime.parse(it) }

private const val CALENDAR = "Calendar"
private const val EVENT = "Event"
private const val NEW_EVENT = "NewEvent"
private const val CHANGE_EVENT = "ChangeEvent"
private const val INVITATION = "Invitation"
private const val INVITE_PEOPLE = "InvitePeople"
