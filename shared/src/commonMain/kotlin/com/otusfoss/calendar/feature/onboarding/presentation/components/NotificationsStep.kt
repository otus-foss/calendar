package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.calendar.brand.elements.CalendarAppIcon
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.TextLink
import com.otusfoss.core.designsystem.shared.controls.elements.wideButtonSize
import com.otusfoss.core.designsystem.shared.onboarding.components.ExampleNotification
import com.otusfoss.core.designsystem.shared.onboarding.components.NotificationStack
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.onboarding.OnboardingTokens

private val exampleReminders =
    listOf(
        ExampleNotification("Coffee with Tim", "14:30 – 15:00 · Corner Café"),
        ExampleNotification("Call with Ada", "16:00 – 16:30"),
        ExampleNotification("Dinner with Grace", "19:00 – 21:00 · Harbor Kitchen"),
        ExampleNotification("Team lunch", "12:00 – 13:00 · Canteen"),
    )

/**
 * Shows what reminders look like, and asks for the permission to show them through [onAllow],
 * where the device needs asking.
 */
@Composable
internal fun ColumnScope.NotificationsStep(
    onAllow: (() -> Unit)?,
    onNext: () -> Unit,
) {
    OnboardingStepBody(
        "Get reminded before events",
        footer = {
            if (onAllow == null) {
                ActionButton("Continue", onNext, Modifier.wideButtonSize(), primary = true)
            } else {
                AllowNotificationsButton(onAllow, onNext)
                TextLink("Not now", onNext, Modifier.align(Alignment.CenterHorizontally))
            }
        },
    ) {
        Spacer(Modifier.weight(1f + PageTokens.CENTER_BIAS))
        NotificationStack(exampleReminders) { CalendarAppIcon(size = OnboardingTokens.stackIcon) }
        Spacer(Modifier.weight(1f - PageTokens.CENTER_BIAS))
    }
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
        Modifier.wideButtonSize(),
        primary = true,
    )
}
