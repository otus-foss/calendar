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
import com.otusfoss.calendar.feature.onboarding.presentation.components.WelcomeStep
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.accounts.presentation.components.ConnectStep
import com.otusfoss.core.avatar.ui.presentation.components.rememberOfferedAvatar
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingAnswer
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
        // Otherwise a finished sign-in would send the user straight on again, and leaving the sign-in
        // for Welcome would still save the account.
        val leavesSignIn = step == OnboardingStep.Connect && target == OnboardingStep.Welcome
        if (target == OnboardingStep.Connect || leavesSignIn) accounts.cancelConnect()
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
                    avatar = { rememberOfferedAvatar(accounts.offers.picture(it), it.name, it.username) },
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
                ReadyStep(answers(accounts, theme, go), onAddAccount, onFinish)
            }
        }
    }
}

/** What the user chose, for the last step, where each answer goes back to its step through [go]. */
private fun answers(
    accounts: AccountsState,
    theme: ThemeSettingsState,
    go: (OnboardingStep) -> Unit,
): List<OnboardingAnswer> =
    listOf(
        OnboardingAnswer("Account", accounts.accounts.joinToString { it.name }) { go(OnboardingStep.Connect) },
        OnboardingAnswer("Look", theme.choice.themeTitle) { go(OnboardingStep.Look) },
    )
