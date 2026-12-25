package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.pages.AboutPageContent
import com.otusfoss.calendar.app.pages.AccountsPage
import com.otusfoss.calendar.app.pages.AppearancePage
import com.otusfoss.calendar.app.pages.CalendarDetailPage
import com.otusfoss.calendar.app.pages.CalendarsPage
import com.otusfoss.calendar.app.pages.EventFormPage
import com.otusfoss.calendar.app.pages.EventPage
import com.otusfoss.calendar.app.pages.InvitationsPage
import com.otusfoss.calendar.app.pages.InvitePeoplePage
import com.otusfoss.calendar.app.pages.SchedulePage
import com.otusfoss.calendar.app.pages.SettingsPage
import com.otusfoss.calendar.app.pages.ThemePage

/** The page that [page] names, one function per page in `app/pages`. */
@Composable
internal fun CalendarPageContent(
    page: CalendarPage,
    context: PageContext,
) {
    when (page) {
        CalendarPage.Schedule -> SchedulePage(context)
        CalendarPage.Invitations -> InvitationsPage(context)
        CalendarPage.Settings -> SettingsPage(context)
        CalendarPage.Accounts -> AccountsPage(context)
        CalendarPage.Appearance -> AppearancePage(context)
        CalendarPage.Theme -> ThemePage(context)
        CalendarPage.Calendars -> CalendarsPage(context)
        is CalendarPage.AboutPage -> AboutPageContent(page, context)
        is CalendarPage.Calendar -> CalendarDetailPage(page, context)
        is CalendarPage.Event -> EventPage(page, context)
        is CalendarPage.EventForm -> EventFormPage(page, context)
        is CalendarPage.InvitePeople -> InvitePeoplePage(page, context)
    }
}
