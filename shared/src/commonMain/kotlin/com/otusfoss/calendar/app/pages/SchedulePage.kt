package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.core.designsystem.shared.pages.components.PageScaffold

/** The first page, which package F1 builds. */
@Composable
internal fun SchedulePage(context: PageContext) {
    context.WithSearch { search ->
        PageScaffold("Schedule", "Open navigation", context.navigation.openSidebar, search = search?.field) {}
    }
}
