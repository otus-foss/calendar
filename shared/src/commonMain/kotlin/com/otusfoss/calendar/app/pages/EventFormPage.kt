package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.EventFormTarget
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.Subpage

/** The form for a new event or for changing one, which package F2 builds. */
@Composable
internal fun EventFormPage(
    page: CalendarPage.EventForm,
    context: PageContext,
) {
    val title =
        when (page.target) {
            is EventFormTarget.New -> "New event"
            is EventFormTarget.Change -> "Edit event"
        }
    Subpage(title, { context.navigation.back(page) }) {}
}
