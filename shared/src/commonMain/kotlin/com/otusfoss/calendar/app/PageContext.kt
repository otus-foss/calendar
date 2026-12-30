package com.otusfoss.calendar.app

/**
 * What every page gets besides its own values. A page takes only this and its own key, so a page
 * can start to use more of it without the routing changing.
 */
internal class PageContext(
    val states: CalendarStates,
    val settings: SharedSettings,
    val navigation: CalendarNavigation,
)
