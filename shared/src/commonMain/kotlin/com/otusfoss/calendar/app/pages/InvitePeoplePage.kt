package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.feature.invitations.presentation.InviteSources
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitePeopleScreen

/** Who to invite to an event. It goes back to the event once the invites are sent. */
@Composable
internal fun InvitePeoplePage(
    page: CalendarPage.InvitePeople,
    context: PageContext,
) {
    val sources =
        remember(context) {
            with(context.states.services) { InviteSources(events, people, availability, changes) }
        }
    InvitePeopleScreen(page.key, sources, onBack = { context.navigation.back(page) })
}
