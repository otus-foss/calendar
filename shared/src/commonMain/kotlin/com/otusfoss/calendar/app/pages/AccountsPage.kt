package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.calendar.app.CalendarAccountAvatars
import com.otusfoss.calendar.app.CalendarAccountService
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.own
import com.otusfoss.core.accounts.presentation.screens.AccountSetupScreen
import com.otusfoss.core.avatar.ui.presentation.components.OwnAvatarEditor

/** The connected accounts, where accounts are added and removed. */
@Composable
internal fun AccountsPage(context: PageContext) {
    val states = context.states
    val avatars = remember(states.ownAvatars) { CalendarAccountAvatars(states.ownAvatars) }
    AccountSetupScreen(
        states.accounts,
        avatars,
        { accounts, email, onDismiss ->
            OwnAvatarEditor(states.ownAvatars, accounts.map { it.own }, email, onDismiss)
        },
        "Accounts",
        CalendarAccountService,
        onBack = { context.navigation.back(CalendarPage.Accounts) },
        removalLoss = { lostChanges(states.services.waitingChanges(it.id)) },
    )
}

/** Says that [count] changes only on the device go with their account; null when there are none. */
private fun lostChanges(count: Int): String? =
    when (count) {
        0 -> null
        1 -> "1 change that hasn't synced will be lost."
        else -> "$count changes that haven't synced will be lost."
    }
