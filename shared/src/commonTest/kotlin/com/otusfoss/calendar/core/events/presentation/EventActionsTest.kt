package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class EventActionsTest {
    private val account = AccountKey("login", "account")
    private val ran = mutableListOf<String>()
    private val actions =
        EventActions(
            edit = { ran += "edit ${it.event.id}" },
            invite = { ran += "invite ${it.event.id}" },
            delete = { ran += "delete ${it.title}" },
            answer = { event, answer -> ran += "$answer ${event.title}" },
        )

    private fun event(access: EventAccess) =
        Occurrence(
            OccurrenceKey(EventKey(account, "e1")),
            CalendarKey(account, "c1"),
            "Standup",
            EventTime.wholeDays(LocalDate(2026, 10, 14)),
            access = access,
        )

    private fun runAll(access: EventAccess): List<String> =
        actions.of(event(access)).onEach { it.onClick() }.map { it.label }

    @Test
    fun anEventOfTheUserOffersWhatItsPageDoes() {
        assertEquals(listOf("Edit", "Invite people", "Delete"), runAll(EventAccess(edit = true)))
        assertEquals(listOf("edit e1", "invite e1", "delete Standup"), ran)
    }

    @Test
    fun anEventOfSomeoneElseOffersTheAnswers() {
        assertEquals(listOf("Accept", "Maybe", "Decline"), runAll(EventAccess(edit = false, answer = true)))
        assertEquals(listOf("Accepted Standup", "Maybe Standup", "Declined Standup"), ran)
    }

    @Test
    fun anEventToLookAtOffersNothing() = assertEquals(emptyList(), runAll(EventAccess(edit = false, answer = false)))
}
