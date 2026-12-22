package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.Subpage

/** Who to invite, with their availability, which package F5 builds. */
@Composable
internal fun InvitePeoplePage(
    page: CalendarPage.InvitePeople,
    context: PageContext,
) {
    Subpage("Invite people", { context.navigation.back(page) }) {}
}
