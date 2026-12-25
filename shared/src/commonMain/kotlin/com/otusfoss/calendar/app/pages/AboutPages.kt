package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.resources.Res
import com.otusfoss.core.settings.presentation.screens.ChangelogScreen
import com.otusfoss.core.settings.presentation.screens.ContributorsScreen

/** The pages at the end of Settings, which are about Calendar itself. */
@Composable
internal fun AboutPageContent(
    page: CalendarPage.AboutPage,
    context: PageContext,
) {
    val back = { context.navigation.back(page) }
    when (page) {
        CalendarPage.Changelog -> ChangelogScreen(::changelogFile, onBack = back)
        CalendarPage.Contributors -> ContributorsScreen(context.states.services.contributors, onBack = back)
        CalendarPage.License -> LicensePage(context, back)
        CalendarPage.OtherSoftware -> OtherSoftwarePage(context, back)
        is CalendarPage.SoftwareLicense -> SoftwareLicensePage(page, back)
    }
}

/** Every change in this build, which Core's `tools/app_changelog.py` writes. */
private suspend fun changelogFile(): String = Res.readBytes("files/changelog.txt").decodeToString()
