package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.resources.Res
import com.otusfoss.core.settings.data.otusLicense
import com.otusfoss.core.settings.data.readSoftware
import com.otusfoss.core.settings.domain.Software
import com.otusfoss.core.settings.presentation.screens.LicenseScreen
import com.otusfoss.core.settings.presentation.screens.OtherSoftwareScreen
import com.otusfoss.core.settings.presentation.screens.SoftwareLicenseScreen

/** The license of Calendar, the suite's shared page. */
@Composable
internal fun LicensePage(context: PageContext) {
    LicenseScreen(
        ::otusLicense,
        SOURCE_CODE,
        onOtherSoftware = { context.navigation.go(CalendarPage.OtherSoftware) },
        onBack = { context.navigation.back(CalendarPage.License) },
    )
}

@Composable
internal fun OtherSoftwarePage(context: PageContext) {
    OtherSoftwareScreen(
        ::otherSoftware,
        onOpen = { context.navigation.go(CalendarPage.SoftwareLicense(it)) },
        onBack = { context.navigation.back(CalendarPage.OtherSoftware) },
    )
}

@Composable
internal fun SoftwareLicensePage(
    page: CalendarPage.SoftwareLicense,
    context: PageContext,
) {
    SoftwareLicenseScreen(page.name, ::otherSoftware, onBack = { context.navigation.back(page) })
}

/** What this build contains, which `./gradlew updateOtherSoftware` lists for Android and iOS apart. */
private suspend fun otherSoftware(): List<Software> =
    readSoftware(Res.readBytes("files/other_software.json").decodeToString())

private const val SOURCE_CODE = "https://github.com/otus-foss/calendar"
