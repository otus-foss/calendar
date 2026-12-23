package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.events.domain.OccurrenceKey

/**
 * Moves between pages. [forget] drops what a closed page kept, so it starts fresh the next time,
 * [picked] hears of each event that opens from a list, and [openSidebar] opens navigation from the
 * Schedule.
 */
internal class CalendarNavigation(
    private val show: (CalendarPage) -> Unit,
    private val forget: (CalendarPage) -> Unit,
    private val picked: (OccurrenceKey) -> Unit,
    val openSidebar: () -> Unit,
) {
    fun go(page: CalendarPage) {
        page.occurrence?.takeIf { it != page.parent?.occurrence }?.let(picked)
        show(page)
    }

    /** Leaves [page] for its parent. Sidebar destinations keep their state, since the user returns to them. */
    fun back(page: CalendarPage) {
        val parent = page.parent ?: return
        show(parent)
        if (page !is CalendarPage.Destination) forget(page)
    }
}
