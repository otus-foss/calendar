package com.otusfoss.calendar

import androidx.compose.ui.window.ComposeUIViewController
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarVisibility
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.calendar.app.SharedSettings
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.deviceStrain
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL

/** One per process, so a screen made again does not sign in with a second client. */
private val services by lazy {
    iosCalendarServices().also { services ->
        services.work.launch { CpuScheduler.shared.easedWhile(deviceStrain()) }
    }
}

/** Whether Calendar is on screen, which `iOSApp` reports. */
fun calendarVisibility(): CalendarVisibility = services.visibility

/** Offers to import the calendar file at [url], which another app hands to Calendar. */
fun openCalendarFile(url: NSURL) = services.imports.open { withContext(Dispatchers.IO) { listOf(readFile(url)) } }

fun mainViewController() =
    SharedSettings(
        DateFormatSettingsState(dateFormatChoice()),
        ThemeSettingsState(themeChoice()),
        AnimationSettingsState(animationChoice()),
        FontSettingsState(fontChoice()),
    ).let { settings ->
        val firstRun = FirstRun(firstRunChoice())
        ComposeUIViewController { App(settings, services, firstRun) }
    }
