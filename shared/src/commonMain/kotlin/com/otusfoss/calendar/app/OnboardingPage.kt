package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.otusfoss.calendar.feature.onboarding.presentation.screens.OnboardingScreen

/**
 * Asks the device for permission to show reminders, which the platform's entry point provides
 * around [App]; null where there is nothing to ask, such as before Android 13 or once it is granted.
 */
val LocalAllowNotifications: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf { null }

/**
 * Whether the first run shows. A device that has not finished it starts it once its saved
 * accounts have loaded and there are none. One that already has an account counts as finished.
 */
@Composable
internal fun rememberOnboarding(
    states: CalendarStates,
    firstRun: FirstRun,
): Boolean {
    var started by rememberSaveable { mutableStateOf(false) }
    val accounts = states.accounts
    LaunchedEffect(accounts.loading) {
        if (accounts.loading || started || firstRun.isFinished) return@LaunchedEffect
        if (accounts.accounts.isEmpty()) started = true else firstRun.finish()
    }
    return started && !firstRun.isFinished
}

/** The first run. [onAddAccount] runs once it has ended because the user wants another account. */
@Composable
internal fun OnboardingPage(
    states: CalendarStates,
    settings: SharedSettings,
    firstRun: FirstRun,
    onAddAccount: () -> Unit,
) {
    OnboardingScreen(
        states.accounts,
        CalendarAccountService,
        settings.theme,
        LocalAllowNotifications.current,
        onAddAccount = {
            firstRun.finish()
            onAddAccount()
        },
        onFinish = firstRun::finish,
    )
}
