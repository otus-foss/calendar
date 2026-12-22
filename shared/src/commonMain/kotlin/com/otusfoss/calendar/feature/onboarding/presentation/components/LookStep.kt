package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody
import com.otusfoss.core.designsystem.shared.pages.components.PageSection
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.settings.presentation.components.ThemePicker

/**
 * Picks the theme from the Theme page's cards. A picked card applies at once, so the step itself
 * shows it. Core's phone preview is left out: it draws a mail inbox.
 */
@Composable
internal fun ColumnScope.LookStep(
    theme: ThemeSettingsState,
    onNext: () -> Unit,
) {
    OnboardingStepBody(
        "Pick a look",
        footer = { ActionButton("Continue", onNext, Modifier.fillMaxWidth(), primary = true) },
    ) {
        PageSection("Themes") { ThemePicker(theme.choice, theme::select, columns = THEME_COLUMNS) }
    }
}

/** Three theme cards a row, so the shipped themes take two rows and the step needs no scrolling. */
private const val THEME_COLUMNS = 3
