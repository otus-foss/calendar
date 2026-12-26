package com.otusfoss.calendar.app

import androidx.compose.runtime.saveable.Saver
import com.otusfoss.calendar.core.calendars.domain.readCalendar
import com.otusfoss.calendar.core.calendars.domain.saved
import com.otusfoss.calendar.core.events.domain.readOccurrence
import com.otusfoss.calendar.core.events.domain.saved
import kotlinx.datetime.LocalDateTime

/**
 * Saves the page as strings: its name, its arguments, then its parent the same way where the page
 * can be opened from more than one. [saved] names every page in a `when` without `else`, so a
 * new page does not compile until it saves. An unknown name restores as the Schedule.
 */
internal val CalendarPageSaver: Saver<CalendarPage, List<String>> =
    Saver(save = { it.saved() }, restore = { it.iterator().readPage() })

internal fun CalendarPage.saved(): List<String> =
    when (this) {
        is CalendarPage.Fixed -> listOf(toString())
        is CalendarPage.Calendar -> listOf(CALENDAR) + key.saved()
        is CalendarPage.SoftwareLicense -> listOf(SOFTWARE_LICENSE, name)
        is CalendarPage.Event -> listOf(EVENT) + key.saved() + parent.saved()
        is CalendarPage.EventForm -> written(target) + parent.saved()
        is CalendarPage.InvitePeople -> listOf(INVITE_PEOPLE) + key.saved() + parent.saved()
    }

private fun written(target: EventFormTarget): List<String> =
    when (target) {
        is EventFormTarget.New -> listOf(NEW_EVENT, target.start?.toString().orEmpty())
        is EventFormTarget.Change -> listOf(CHANGE_EVENT) + target.key.saved()
    }

internal fun Iterator<String>.readPage(): CalendarPage =
    when (val name = next()) {
        CALENDAR -> CalendarPage.Calendar(readCalendar())
        SOFTWARE_LICENSE -> CalendarPage.SoftwareLicense(next())
        EVENT -> CalendarPage.Event(readOccurrence(), readPage())
        NEW_EVENT -> CalendarPage.EventForm(EventFormTarget.New(readStart()), readPage())
        CHANGE_EVENT -> CalendarPage.EventForm(EventFormTarget.Change(readOccurrence()), readPage())
        INVITE_PEOPLE -> CalendarPage.InvitePeople(readOccurrence(), readPage())
        else -> CalendarPage.fixed.firstOrNull { it.toString() == name } ?: CalendarPage.Schedule
    }

private fun Iterator<String>.readStart() = next().ifEmpty { null }?.let { LocalDateTime.parse(it) }

private const val CALENDAR = "Calendar"
private const val SOFTWARE_LICENSE = "SoftwareLicense"
private const val EVENT = "Event"
private const val NEW_EVENT = "NewEvent"
private const val CHANGE_EVENT = "ChangeEvent"
private const val INVITE_PEOPLE = "InvitePeople"
