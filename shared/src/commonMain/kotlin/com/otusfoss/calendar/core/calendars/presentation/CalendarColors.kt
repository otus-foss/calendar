package com.otusfoss.calendar.core.calendars.presentation

import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * The colors for new calendars beside these, the least used first. Those used as little come in
 * the order the color sheet lists them.
 */
internal fun List<UserCalendar>.colorsByUse(): List<FolderColor> {
    val used = groupingBy { FolderColor.nearest(it.color) }.eachCount()
    return (FolderColor.entries - FolderColor.Default).sortedBy { used[it] ?: 0 }
}

/** The CSS name that reads back as this color. */
internal val FolderColor.css: String get() = label.lowercase()
