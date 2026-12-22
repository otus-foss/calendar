package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.calendar.core.events.presentation.EventActions

/**
 * What an event held on [page] offers. Its form and its people open over the page, and back returns
 * there. Delete and an answer happen in place, with Undo.
 */
@Composable
internal fun PageContext.eventActions(page: CalendarPage): EventActions =
    remember(this, page) {
        val services = states.services
        EventActions(
            edit = { key -> navigation.go(CalendarPage.EventForm(EventFormTarget.Change(key), parent = page)) },
            invite = { key -> navigation.go(CalendarPage.InvitePeople(key, parent = page)) },
            delete = { event -> states.deletion.delete(event) },
            answer = { event, answer ->
                services.changes.answered(answer) {
                    services.invitations.answer(event.key.event, answer, event.calendar)
                }
            },
        )
    }
