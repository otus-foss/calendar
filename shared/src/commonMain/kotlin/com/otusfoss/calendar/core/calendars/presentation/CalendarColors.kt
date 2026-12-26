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

/** The CSS color for [text], a color from a calendar file; null when it is none the app can show. */
internal fun cssColor(text: String?): String? =
    text?.let { HEX.matchAt(it, 0)?.value ?: names.firstOrNull { name -> name.equals(it, ignoreCase = true) } }

private val HEX = Regex("#[0-9A-Fa-f]{6}")
private val names = (FolderColor.entries - FolderColor.Default).map { it.css }

/** The CSS name that reads back as this color. */
internal val FolderColor.css: String get() = label.lowercase()
