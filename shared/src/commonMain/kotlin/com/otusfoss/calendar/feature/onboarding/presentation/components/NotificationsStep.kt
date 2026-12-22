package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.TextLink
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody

/** Asks for the permission to show reminders through [onAllow], where the device needs asking. */
@Composable
internal fun ColumnScope.NotificationsStep(
    onAllow: (() -> Unit)?,
    onNext: () -> Unit,
) {
    OnboardingStepBody(
        "Get reminded before events",
        footer = {
            if (onAllow == null) {
                ActionButton("Continue", onNext, Modifier.fillMaxWidth(), primary = true)
            } else {
                AllowNotificationsButton(onAllow, onNext)
                TextLink("Not now", onNext, Modifier.align(Alignment.CenterHorizontally))
            }
        },
    ) {}
}

@Composable
private fun AllowNotificationsButton(
    onAllow: () -> Unit,
    onNext: () -> Unit,
) {
    ActionButton(
        "Allow notifications",
        {
            onAllow()
            onNext()
        },
        Modifier.fillMaxWidth(),
        primary = true,
    )
}
