package com.otusfoss.calendar.app

/**
 * Moves between pages. [forget] drops what a closed page kept, so it starts fresh the next time,
 * and [openSidebar] opens navigation from the Schedule.
 */
internal class CalendarNavigation(
    private val show: (CalendarPage) -> Unit,
    private val forget: (CalendarPage) -> Unit,
    val openSidebar: () -> Unit,
) {
    fun go(page: CalendarPage) = show(page)

    /** Leaves [page] for its parent. Sidebar destinations keep their state, since the user returns to them. */
    fun back(page: CalendarPage) {
        val parent = page.parent ?: return
        show(parent)
        if (page !is CalendarPage.Destination) forget(page)
    }
}
