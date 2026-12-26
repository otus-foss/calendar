package com.otusfoss.calendar.feature.search.presentation.components

/** What a search can be narrowed by, in the order of its pills, named as its sheet is. */
enum class SearchFilter(
    val title: String,
) {
    People("People"),
    Date("Date"),
    Calendars("Calendars"),
}
