package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.Subpage

/** One occurrence of an event, which package F2 builds. */
@Composable
internal fun EventPage(
    page: CalendarPage.Event,
    context: PageContext,
) {
    Subpage("Event", { context.navigation.back(page) }) {}
}
