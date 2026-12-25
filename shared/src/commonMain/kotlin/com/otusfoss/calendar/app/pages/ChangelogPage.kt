package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.resources.Res
import com.otusfoss.core.settings.presentation.screens.ChangelogScreen

/** Everything that changed in Calendar, the suite's shared page. */
@Composable
internal fun ChangelogPage(context: PageContext) {
    ChangelogScreen(::changelogFile, onBack = { context.navigation.back(CalendarPage.Changelog) })
}

/** Every change in this build, which Core's `tools/app_changelog.py` writes. */
private suspend fun changelogFile(): String = Res.readBytes("files/changelog.txt").decodeToString()
