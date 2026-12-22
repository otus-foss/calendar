package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.calendar.schedule.components.SchedulePhoneScreen
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody
import com.otusfoss.core.designsystem.shared.pages.components.PageSection
import com.otusfoss.core.designsystem.shared.settings.components.ThemePhonePreview
import com.otusfoss.core.designsystem.shared.settings.components.rememberPhoneExpansion
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.settings.presentation.components.ThemePicker

/**
 * Picks the theme with the Theme page's parts: the phone under the title shows a Schedule, above the
 * theme cards. A picked card applies at once, so the phone and the step show it.
 */
@Composable
internal fun ColumnScope.LookStep(
    theme: ThemeSettingsState,
    onNext: () -> Unit,
) {
    val phone = rememberPhoneExpansion()
    OnboardingStepBody(
        "Pick a look",
        footer = { ActionButton("Continue", onNext, Modifier.fillMaxWidth(), primary = true) },
    ) {
        ThemePhonePreview(theme.choice.palette, phone) { SchedulePhoneScreen(phone) }
        PageSection("Themes") { ThemePicker(theme.choice, theme::select, columns = THEME_COLUMNS) }
    }
}

/** Three theme cards a row, so the shipped themes take two rows and the step needs no scrolling. */
private const val THEME_COLUMNS = 3
