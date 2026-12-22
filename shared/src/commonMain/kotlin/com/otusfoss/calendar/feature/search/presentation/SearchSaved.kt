package com.otusfoss.calendar.feature.search.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.people.domain.Person
import kotlinx.datetime.LocalDate

/** A search as saved state keeps it. The results are looked up again. */
data class SearchSaved(
    val open: Boolean = false,
    val showingResults: Boolean = false,
    val query: EventQuery = EventQuery(),
)

/** [SearchSaved] as strings and flags, which [restore] turns back into a search. */
internal fun searchSaver(restore: (SearchSaved) -> SearchState): Saver<SearchState, Any> =
    listSaver(save = { written(it.saved()) }, restore = { restore(readSearch(it)) })

fun written(saved: SearchSaved): List<Any> =
    listOf(
        saved.open,
        saved.showingResults,
        saved.query.text,
        ArrayList(
            saved.query.days
                ?.let { listOf(it.start.toString(), it.endInclusive.toString()) }
                .orEmpty(),
        ),
        ArrayList(saved.query.people.flatMap { listOf(it.email, it.name.orEmpty()) }),
        ArrayList(saved.query.calendars.flatMap { listOf(it.account.loginId, it.account.accountId, it.id) }),
    )

fun readSearch(values: List<Any>): SearchSaved {
    val (days, people, calendars) = values.drop(TEXT_AT + 1).map { list -> (list as List<*>).map { it as String } }
    return SearchSaved(
        open = values[0] as Boolean,
        showingResults = values[1] as Boolean,
        query =
            EventQuery(
                text = values[TEXT_AT] as String,
                people =
                    people.chunked(PERSON_PARTS).map { (email, name) -> Person(email, name.ifEmpty { null }) }.toSet(),
                calendars =
                    calendars
                        .chunked(CALENDAR_PARTS)
                        .map { (login, account, id) -> CalendarKey(AccountKey(login, account), id) }
                        .toSet(),
                days = days.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it[0])..LocalDate.parse(it[1]) },
            ),
    )
}

private const val TEXT_AT = 2
private const val PERSON_PARTS = 2
private const val CALENDAR_PARTS = 3
