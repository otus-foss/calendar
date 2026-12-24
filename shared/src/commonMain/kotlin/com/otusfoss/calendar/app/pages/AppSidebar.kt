package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.CalendarStates
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.withCalendars
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsState
import com.otusfoss.calendar.feature.sidebar.presentation.components.CalendarSidebar
import com.otusfoss.calendar.feature.sidebar.presentation.components.SidebarActions
import com.otusfoss.calendar.feature.sidebar.presentation.components.SidebarContent
import com.otusfoss.calendar.feature.sidebar.presentation.components.rememberInstalledBuild
import com.otusfoss.core.avatar.ui.presentation.OwnAccount
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The sidebar, which marks the Invitations card while [current] is that page. */
@Composable
internal fun AppSidebar(
    sidebar: SidebarState,
    current: CalendarPage,
    context: PageContext,
) {
    val states = context.states
    val scope = rememberCoroutineScope()
    val loaded by states.services.calendars.accounts
        .collectAsState()
    val pending by states.services.invitations.pending
        .collectAsState(emptyList())
    val accounts = loaded.orEmpty().withCalendars
    val calendars = CalendarsState(states.services.calendars, states.services.changes)
    val open = { page: CalendarPage ->
        context.navigation.go(page)
        scope.launch { sidebar.close() }
    }
    ForgetRemovedChoice(states)
    CalendarSidebar(
        sidebar,
        SidebarContent(
            accounts,
            chosen = states.chosenAccount,
            avatars = accountAvatars(states, accounts),
            pending = pending,
            noLogins = !states.accounts.loading && states.accounts.accounts.isEmpty(),
            invitationsOpen = current == CalendarPage.Invitations,
            build = rememberInstalledBuild(),
        ),
        SidebarActions(
            onPickAccount = { states.chosenAccount = it },
            onShownChange = calendars::setShown,
            onInvitations = { open(CalendarPage.Invitations) },
            onSettings = { open(CalendarPage.Settings) },
        ),
    )
}

/** A login can lose one of its accounts, or the last calendar in it; the pages then show every account again. */
@Composable
private fun ForgetRemovedChoice(states: CalendarStates) {
    val chosen = states.chosenAccount ?: return
    LaunchedEffect(chosen) {
        states.services.calendars
            .removed(chosen)
            .first { it }
        states.chosenAccount = null
    }
}

/** Each account's avatar: that of its first address, or its initials until one loads. */
@Composable
private fun accountAvatars(
    states: CalendarStates,
    accounts: List<CalendarAccount>,
): Map<AccountKey, ChipAvatar> {
    val owners = accounts.associate { it.key to OwnAccount(it.key.loginId, it.name, it.addresses) }
    LaunchedEffect(owners) { states.ownAvatars.load(owners.values.toList()) }
    return owners.mapValues { (_, owner) ->
        val address = owner.addresses.firstOrNull().orEmpty()
        states.ownAvatars.accountAvatar(owner).toChipAvatarOr(owner.name, address)
    }
}
