package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext

/** The pages at the end of Settings, which are about Calendar itself. */
@Composable
internal fun AboutPageContent(
    page: CalendarPage.AboutPage,
    context: PageContext,
) {
    when (page) {
        CalendarPage.License -> LicensePage(context)
        CalendarPage.OtherSoftware -> OtherSoftwarePage(context)
        is CalendarPage.SoftwareLicense -> SoftwareLicensePage(page, context)
    }
}
