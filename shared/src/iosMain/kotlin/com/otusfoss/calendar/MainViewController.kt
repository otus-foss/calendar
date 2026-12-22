package com.otusfoss.calendar

import androidx.compose.ui.window.ComposeUIViewController
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarVisibility
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.calendar.app.SharedSettings
import com.otusfoss.core.settings.presentation.AnimationSettingsState
import com.otusfoss.core.settings.presentation.DateFormatSettingsState
import com.otusfoss.core.settings.presentation.FontSettingsState
import com.otusfoss.core.settings.presentation.ThemeSettingsState

/** One per process, so a screen made again does not sign in with a second client. */
private val services by lazy { iosCalendarServices() }

/** Whether Calendar is on screen, which `iOSApp` reports. */
fun calendarVisibility(): CalendarVisibility = services.visibility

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
