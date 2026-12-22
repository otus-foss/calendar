package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.accounts.presentation.ConnectStatus
import com.otusfoss.core.accounts.presentation.components.ConnectAccountFields
import com.otusfoss.core.accounts.presentation.components.ConnectButton
import com.otusfoss.core.accounts.presentation.components.ConnectDraft
import com.otusfoss.core.accounts.presentation.components.OfferedAccountsAction
import com.otusfoss.core.accounts.presentation.components.PROVIDERS_LABEL
import com.otusfoss.core.accounts.presentation.components.rememberConnectDraft
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.controls.elements.ActionButton
import com.otusfoss.core.designsystem.shared.controls.elements.TextLink
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.onboarding.components.OnboardingStepBody
import com.otusfoss.core.designsystem.shared.pages.elements.isShortWindow
import com.otusfoss.core.designsystem.shared.rows.components.DockSide

/**
 * Signs in to the account, which the first run cannot go on without, with one tap when Mail has it.
 * A successful sign-in moves on by itself; coming back here with an account connected offers
 * Continue as well. Mail's accounts and the link that says which servers work hide while the
 * keyboard is up.
 */
@Composable
internal fun ColumnScope.ConnectStep(
    accounts: AccountsState,
    service: AccountService,
    onNext: () -> Unit,
) {
    var providers by rememberSaveable { mutableStateOf(false) }
    val draft = rememberConnectDraft()
    val typing = isKeyboardUp()
    // In a short window the footer would leave the fields no room.
    val short = isShortWindow()
    LaunchedEffect(accounts.status) {
        if (accounts.status is ConnectStatus.Connected) onNext()
    }
    OnboardingStepBody(
        "Connect your account",
        footer = {
            // While typing, the footer holds only the button, so it does not crowd the fields.
            if (!typing && !short) MailAccounts(draft, accounts, DockSide.Bottom)
            ConnectButton(draft, accounts)
            if (accounts.accounts.isNotEmpty()) ActionButton("Continue", onNext, Modifier.fillMaxWidth())
            if (!typing) TextLink(PROVIDERS_LABEL, { providers = true }, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        // The bar leads there, so the button shows without scrolling.
        if (short) MailAccounts(draft, accounts, DockSide.Top)
        ConnectAccountFields(draft, accounts, service)
    }
    if (providers) CalendarProvidersSheet { providers = false }
}

@Composable
private fun MailAccounts(
    draft: ConnectDraft,
    accounts: AccountsState,
    side: DockSide,
) {
    OfferedAccountsAction(draft, accounts, "Mail", side) {
        // Its picture is on the server, which Calendar can't ask before it is signed in.
        null.toChipAvatarOr(it.name, it.username)
    }
}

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
