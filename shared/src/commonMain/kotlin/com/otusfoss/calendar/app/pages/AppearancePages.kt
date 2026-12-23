package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.calendar.schedule.components.SchedulePhoneScreen
import com.otusfoss.core.settings.presentation.components.appearanceSections
import com.otusfoss.core.settings.presentation.screens.AppearanceSettingsScreen
import com.otusfoss.core.settings.presentation.screens.ThemeSettingsScreen

/** Appearance, the suite's shared page. */
@Composable
internal fun AppearancePage(context: PageContext) {
    val settings = context.settings
    val navigation = context.navigation
    AppearanceSettingsScreen(
        appearanceSections(
            settings.dateFormat,
            settings.theme,
            settings.animation,
            settings.font,
            openTheme = { navigation.go(CalendarPage.Theme) },
        ),
        onBack = { navigation.back(CalendarPage.Appearance) },
    )
}

/** The theme and accent, tried on a phone that shows a Schedule. */
@Composable
internal fun ThemePage(context: PageContext) {
    ThemeSettingsScreen(
        context.settings.theme,
        onBack = { context.navigation.back(CalendarPage.Theme) },
        phoneScreen = { _, phone -> SchedulePhoneScreen(phone) },
    )
}
