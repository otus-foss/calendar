package com.otusfoss.calendar.feature.search.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.calendars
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateRange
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

    /** Everyone the user has events with, for the People sheet. */
    var everyone by mutableStateOf(emptyList<Person>())
        private set

    /** Every account's calendars, hidden ones too, so a picked one can always be named. */
    var accounts by mutableStateOf(calendars.value.orEmpty())
        private set

    private var found by mutableStateOf<List<Occurrence>?>(null)

    /** Set from the moment the user opens the search until its field has the keyboard. */
    var wantsKeyboard by mutableStateOf(false)
        private set

    /** The accounts and calendars the search looks in, which are the ones whose events show. */
    val offered: List<CalendarAccount> by derivedStateOf {
        val chosen = account()
        accounts
            .filter { chosen == null || it.key == chosen }
            .map { it.copy(calendars = it.calendars.filter { calendar -> calendar.shown }) }
            .filter { it.calendars.isNotEmpty() }
    }

    /** The events found; null until what is asked has its first answer. */
    val results: List<Occurrence>? by derivedStateOf {
        val shown = offered.calendars.mapTo(mutableSetOf()) { it.key }
        // Until the calendars are read, nothing says which are hidden.
        found?.filter { accounts.isEmpty() || it.calendar in shown }
    }

    /** The [results] under the days they fall on. */
    val days: List<SearchDay>? by derivedStateOf { results?.let { searchDays(it, query.days) } }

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
                    if (wanted.blank) emit(null) else emitAll(search.find(wanted))
                }.collect { found = it }
        }
        scope.launch { calendars.collect { accounts = it.orEmpty() } }
        scope.launch { search.people.collect { everyone = it } }
    }

    /** What to keep so the search is as it was after another page, or after the process stopped. */
    fun saved(): SearchSaved = SearchSaved(open, showingResults, query)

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

    fun pickPeople(people: Set<Person>) = ask(query.copy(people = people))

    fun pickDays(days: LocalDateRange?) = ask(query.copy(days = days))

    fun pickCalendars(calendars: Set<CalendarKey>) = ask(query.copy(calendars = calendars))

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

    /** What ✕ does: the text goes first, and without one the search. */
    fun clear() {
        if (query.text.isEmpty()) close() else type("")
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
