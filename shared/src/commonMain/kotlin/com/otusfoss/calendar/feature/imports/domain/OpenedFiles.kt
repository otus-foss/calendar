package com.otusfoss.calendar.feature.imports.domain

/** What picked files hold: the [calendars], and the names of those that are [unreadable]. */
class OpenedFiles(
    val calendars: List<CalendarFile>,
    val unreadable: List<String>,
)
