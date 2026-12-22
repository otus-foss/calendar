package com.otusfoss.calendar.app.pages

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_mail
import com.otusfoss.core.designsystem.resources.symbol_settings
import com.otusfoss.core.designsystem.shared.sidebar.components.Sidebar
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import com.otusfoss.core.designsystem.shared.sidebar.elements.SidebarEntry
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import kotlinx.coroutines.launch

/**
 * The sidebar, which marks [current]. Package F4 builds the account switcher, the Invitations
 * card, the calendars, and the footer in place of these two entries.
 */
@Composable
internal fun AppSidebar(
    sidebar: SidebarState,
    current: CalendarPage,
    context: PageContext,
) {
    val scope = rememberCoroutineScope()
    val open = { page: CalendarPage ->
        context.navigation.go(page)
        scope.launch { sidebar.close() }
    }
    Sidebar(sidebar, "Calendar", header = { Spacer(Modifier.height(PageTokens.pageInset)) }) {
        SidebarEntry(
            "Invitations",
            Res.drawable.symbol_mail,
            selected = current == CalendarPage.Invitations,
            onClick = { open(CalendarPage.Invitations) },
        )
        SidebarEntry(
            "Settings",
            Res.drawable.symbol_settings,
            selected = current == CalendarPage.Settings,
            onClick = { open(CalendarPage.Settings) },
        )
    }
}
