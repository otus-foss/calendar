package com.otusfoss.calendar.feature.exports.presentation

import com.otusfoss.calendar.core.events.presentation.counted

/** What the toast says once a file with this many [events] is saved. */
internal fun exportedText(events: Int): String = "Exported ${counted(events, "event")}"

internal const val EXPORT_FAILED = "Couldn't export your calendars"
