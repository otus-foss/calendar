package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.feature.sidebar.domain.InstalledBuild
import com.otusfoss.calendar.feature.sidebar.presentation.CalendarSidebarState
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_mail
import com.otusfoss.core.designsystem.shared.controls.elements.CountBadge
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.sidebar.components.Sidebar
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarFooter
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarHeader
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import com.otusfoss.core.designsystem.shared.sidebar.elements.SidebarCalendarEntry
import com.otusfoss.core.designsystem.shared.sidebar.elements.SidebarCaption
import com.otusfoss.core.designsystem.shared.sidebar.elements.SidebarEntry
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing

/** What the sidebar shows. */
data class SidebarContent(
    val accounts: List<CalendarAccount> = emptyList(),
    val chosen: AccountKey? = null,
    val avatars: Map<AccountKey, ChipAvatar> = emptyMap(),
    val pending: List<Invitation> = emptyList(),
    /** Whether the device holds no login at all. */
    val noLogins: Boolean = false,
    val invitationsOpen: Boolean = false,
    val build: InstalledBuild? = null,
)

/** What the sidebar's rows do. */
data class SidebarActions(
    val onPickAccount: (AccountKey?) -> Unit,
    val onShownChange: (CalendarKey, Boolean) -> Unit,
    val onInvitations: () -> Unit,
    val onSettings: () -> Unit,
)

/**
 * The sidebar: the account switcher and Settings, the Invitations, and the calendars, each
 * shown or hidden by a tap. With one account there is nothing to switch and no account caption.
 */
@Composable
fun CalendarSidebar(
    sidebar: SidebarState,
    content: SidebarContent,
    actions: SidebarActions,
) {
    val state = CalendarSidebarState(content.accounts, content.chosen)
    var picking by rememberSaveable { mutableStateOf(false) }
    Sidebar(
        sidebar,
        state.title,
        header = {
            SidebarHeader(
                state.title,
                avatars = state.listed.mapNotNull { content.avatars[it.key] },
                pickLabel = "Switch account",
                onPick = if (state.picks) ({ picking = true }) else null,
                onSettings = actions.onSettings,
                subtitle = "No accounts yet".takeIf { content.noLogins },
            )
        },
        footer = { content.build?.let { SidebarFooter(it.channel.name, it.version) } },
    ) {
        SidebarEntry(
            "Invitations",
            Res.drawable.symbol_mail,
            selected = content.invitationsOpen,
            onClick = actions.onInvitations,
        ) { state.invitationCount(content.pending)?.let { CountBadge(it) } }
        state.listed.forEach { AccountCalendars(it, state.captioned, actions.onShownChange) }
    }
    if (picking) {
        // A chosen account that is not there marks no row, as neither shows.
        AccountScopeSheet(content, content.chosen, actions.onPickAccount, onDismiss = { picking = false })
    }
}

@Composable
private fun AccountCalendars(
    account: CalendarAccount,
    captioned: Boolean,
    onShownChange: (CalendarKey, Boolean) -> Unit,
) {
    if (captioned) SidebarCaption(account.name) else Spacer(Modifier.height(Spacing.l))
    account.calendars.forEach { calendar ->
        SidebarCalendarEntry(
            calendar.name,
            FolderColor.nearest(calendar.color),
            calendar.shown,
            onShownChange = { onShownChange(calendar.key, it) },
        )
    }
}
