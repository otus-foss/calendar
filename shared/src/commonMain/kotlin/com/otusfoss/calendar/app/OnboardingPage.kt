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
 * Whether the first run shows, or null until the device has read its saved accounts. A device
 * without one starts the first run, and one that has an account counts as finished. Accounts that
 * cannot be read may be there, so the pages open, and the Accounts page says what is wrong.
 */
@Composable
internal fun rememberOnboarding(
    services: CalendarServices,
    firstRun: FirstRun,
): Boolean? {
    var needed by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(services, firstRun) {
        if (needed != null || firstRun.isFinished) return@LaunchedEffect
        val saved = services.savedAccounts()
        if (saved == SavedAccounts.Some) firstRun.finish()
        needed = saved == SavedAccounts.None
    }
    return if (firstRun.isFinished) false else needed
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
