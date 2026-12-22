package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.Subpage

/** The invitations waiting for an answer, which package F5 builds. */
@Composable
internal fun InvitationsPage(context: PageContext) {
    Subpage("Invitations", { context.navigation.back(CalendarPage.Invitations) }) {}
}

/** One invitation, which package F5 builds. */
@Composable
internal fun InvitationPage(
    page: CalendarPage.Invitation,
    context: PageContext,
) {
    Subpage("Invitation", { context.navigation.back(page) }) {}
}
