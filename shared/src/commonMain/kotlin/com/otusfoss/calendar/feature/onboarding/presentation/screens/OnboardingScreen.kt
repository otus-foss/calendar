package com.otusfoss.calendar.feature.onboarding.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.feature.onboarding.presentation.OnboardingStep
import com.otusfoss.calendar.feature.onboarding.presentation.components.CalendarProvidersSheet
import com.otusfoss.calendar.feature.onboarding.presentation.components.LookStep
import com.otusfoss.calendar.feature.onboarding.presentation.components.NotificationsStep
import com.otusfoss.calendar.feature.onboarding.presentation.components.ReadyStep
import com.otusfoss.calendar.feature.onboarding.presentation.components.StepChoice
import com.otusfoss.calendar.feature.onboarding.presentation.components.WelcomeStep
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.accounts.presentation.components.ConnectStep
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingFrame
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.settings.presentation.themeTitle

/**
 * The first run: a welcome, the account sign-in it cannot go on without, permission to remind,
 * the theme, and a summary whose button runs [onFinish]. Each choice is saved as it is made, so
 * leaving early loses nothing. [allowNotifications] asks the device for permission, and the step
 * for it is left out where it is null, as there is nothing to ask. [onAddAccount] ends the first
 * run and opens the page that adds accounts.
 */
@Composable
fun OnboardingScreen(
    accounts: AccountsState,
    service: AccountService,
    theme: ThemeSettingsState,
    allowNotifications: (() -> Unit)?,
    onAddAccount: () -> Unit,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(OnboardingStep.Welcome) }
    // Decided once, so granting the permission does not change how many steps there are.
    val asks = rememberSaveable { allowNotifications != null }
    // From the first step on, so Mail has answered by the time the sign-in shows.
    LaunchedEffect(accounts) { accounts.offers.load() }
    val steps = OnboardingStep.entries.filter { asks || it != OnboardingStep.Notifications }
    val index = steps.indexOf(step)
    val go = { target: OnboardingStep ->
        // Otherwise a finished sign-in would send the user straight on again.
        if (target == OnboardingStep.Connect) accounts.cancelConnect()
        step = target
    }
    val next = { go(steps[index + 1]) }
    // The first and last steps have nothing to go back to.
    val back = steps.getOrNull(index - 1)?.takeIf { step != OnboardingStep.Ready }?.let { { go(it) } }
    OnboardingFrame(index + 1 to steps.size, back) {
        when (step) {
            OnboardingStep.Welcome -> {
                WelcomeStep(next)
            }

            OnboardingStep.Connect -> {
                ConnectStep(
                    accounts,
                    service,
                    otherApp = "Mail",
                    avatar = {
                        // Its picture is on the server, which Calendar can't ask before it is signed in.
                        null.toChipAvatarOr(it.name, it.username)
                    },
                    providersSheet = { CalendarProvidersSheet(it) },
                    onNext = next,
                )
            }

            OnboardingStep.Notifications -> {
                NotificationsStep(allowNotifications, next)
            }

            OnboardingStep.Look -> {
                LookStep(theme, next)
            }

            OnboardingStep.Ready -> {
                ReadyStep(choices(accounts, theme), go, onAddAccount, onFinish)
            }
        }
    }
}

/** What the user chose, for the last step's rows. */
private fun choices(
    accounts: AccountsState,
    theme: ThemeSettingsState,
): List<StepChoice> =
    listOf(
        StepChoice(OnboardingStep.Connect, "Account", accounts.accounts.joinToString { it.name }),
        StepChoice(OnboardingStep.Look, "Look", theme.choice.themeTitle),
    )
