package com.otusfoss.calendar.feature.search.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.domain.follow
import com.otusfoss.calendar.core.calendars.domain.withCalendars
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.events.domain.EventSearch
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** How long typing pauses before the search looks, as Mail's searches wait. */
val TYPING_PAUSE = 300.milliseconds

/**
 * The Schedule's search over what [search] finds, in the calendars of [calendars] that show and
 * belong to the [account] the user chose, or to any account for null. While [open] the panel holds
 * it: first as a room with the pills and the results as they come, then, once [showingResults], with
 * the results on the page.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchState(
    search: EventSearch,
    calendars: StateFlow<List<CalendarAccount>?>,
    scope: CoroutineScope,
    val clock: DeviceClock,
    private val account: () -> AccountKey? = { null },
    saved: SearchSaved = SearchSaved(),
) {
    var open by mutableStateOf(saved.open)
        private set

    var showingResults by mutableStateOf(saved.showingResults)
        private set

    private val asked = MutableStateFlow(saved.query)

    var query by mutableStateOf(saved.query)
        private set

    /** Everyone the user has events with, for the People sheet; null until read. Followed only while [open]. */
    var everyone by mutableStateOf<List<Person>?>(null)
        private set

    /** Every account's calendars, hidden ones too, so a picked one can always be named. */
    var accounts by mutableStateOf(calendars.value.orEmpty())
        private set

    private var found by mutableStateOf<Found?>(null)

    /** Set when the user opens the search or clears its text, until its field has the keyboard. */
    var wantsKeyboard by mutableStateOf(false)
        private set

    /** The accounts and calendars the search looks in, which are the ones whose events show. */
    val offered: List<CalendarAccount> by derivedStateOf { offeredOf(accounts, account()) }

    /** The events found; null until what is asked has its first answer. */
    val results: List<Occurrence>? by derivedStateOf {
        val shown = offered.calendars.mapTo(mutableSetOf()) { it.key }
        // Until the calendars are read, nothing says which are hidden.
        found?.events?.filter { accounts.isEmpty() || it.calendar in shown }
    }

    /** What [results] answer, which lags [query] while a new answer loads; null without one. */
    val answered: EventQuery? get() = found?.asked

    /** The [results] under the days they fall on. */
    val days: List<SearchDay>? by derivedStateOf { results?.let { searchDays(it, answered?.days) } }

    /** Whether the panel holds the search's room rather than leaving the results to the page. */
    val roomOpen: Boolean get() = open && !showingResults

    /** Whether there is something for ✕ to take away. */
    val clearable: Boolean get() = open && (query.text.isNotEmpty() || !query.blank)

    init {
        var looked = saved.query.text
        scope.launch {
            asked
                .transformLatest { wanted ->
                    // Only typing waits: a picked filter, a cleared field, and a restored search look at once.
                    if (wanted.text != looked && wanted.text.isNotBlank()) delay(TYPING_PAUSE)
                    looked = wanted.text
                    if (wanted.blank) emit(null) else emitAll(search.find(wanted).map { Found(it, wanted) })
                }.collect { found = it }
        }
        scope.launch {
            calendars.combine(snapshotFlow { account() }, ::Pair).collect { (read, chosen) ->
                accounts = read.orEmpty()
                // Unread calendars say nothing about what can still be picked.
                if (read != null) narrow { pickedFrom(offeredOf(read, chosen)) }
            }
        }
        // Reading people makes the search index of every event, so a closed search does not read them.
        scope.launch {
            snapshotFlow { open }.collectLatest { open -> if (open) search.people.collect { everyone = it } }
        }
    }

    /** What to keep so the search is as it was after another page, or after the process stopped. */
    val saved: SearchSaved get() = SearchSaved(open, showingResults, query)

    fun open() {
        open = true
        showingResults = false
        wantsKeyboard = true
    }

    fun keyboardShown() {
        wantsKeyboard = false
    }

    /** Ends the search and forgets what it asked. */
    fun close() {
        open = false
        showingResults = false
        wantsKeyboard = false
        ask(EventQuery())
    }

    fun type(text: String) = ask(query.copy(text = text))

    /** Takes what a filter sheet picked, as a change to the query. */
    fun narrow(change: EventQuery.() -> EventQuery) = ask(query.change())

    /** Puts the results on the page. A search for nothing has none to put there. */
    fun showResults() {
        if (!query.blank) showingResults = true
    }

    /** Takes the results back into the panel, to change what is asked. */
    fun edit() {
        showingResults = false
    }

    /** What closing the room does: its results go to the page, and a search for nothing ends. */
    fun leave() {
        if (query.blank) close() else showResults()
    }

    /** What ✕ does: the text goes first and then the filters, and the field waits for more. */
    fun clear() {
        ask(if (query.text.isEmpty()) EventQuery() else query.copy(text = ""))
        wantsKeyboard = true
    }

    private fun ask(next: EventQuery) {
        query = next
        asked.value = next
        if (next.blank) {
            found = null
            showingResults = false
        }
    }
}

/** What a search found, with what was [asked] for it, so old results never stand under new days. */
private class Found(
    val events: List<Occurrence>,
    val asked: EventQuery,
)

/** The shown calendars of the [chosen] account, or of every account for null. */
private fun offeredOf(
    accounts: List<CalendarAccount>,
    chosen: AccountKey?,
): List<CalendarAccount> =
    accounts
        .filter { chosen == null || it.key == chosen }
        .map { it.copy(calendars = it.calendars.filter { calendar -> calendar.shown }) }
        .withCalendars

/** Without picks of calendars that are not [offered] any more, which would filter without showing it. */
private fun EventQuery.pickedFrom(offered: List<CalendarAccount>): EventQuery =
    // A calendar made on this device keeps its pick when the server gives it its own key.
    copy(calendars = calendars.mapNotNullTo(mutableSetOf()) { offered.follow(it)?.key })
