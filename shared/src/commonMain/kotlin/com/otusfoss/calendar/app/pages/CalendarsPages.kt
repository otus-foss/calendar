package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.Subpage

/** Every account's calendars, which package F4 builds. */
@Composable
internal fun CalendarsPage(context: PageContext) {
    Subpage("Calendars", { context.navigation.back(CalendarPage.Calendars) }) {}
}

/** One calendar's name, color, and visibility, which package F4 builds. */
@Composable
internal fun CalendarDetailPage(
    page: CalendarPage.Calendar,
    context: PageContext,
) {
    Subpage("Calendar", { context.navigation.back(page) }) {}
}
