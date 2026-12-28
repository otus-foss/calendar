package com.otusfoss.calendar.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.feature.search.presentation.SearchSaved
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.TYPING_PAUSE
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

/** What a search keeps of what was picked, and what its results stand under while a new answer loads. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchNarrowingTest {
    private val calendars = MutableStateFlow(SampleCalendars.accounts)
    private val search = LiveSearch()
    private var chosen by mutableStateOf<AccountKey?>(null)

    @Test
    fun aPickedCalendarThatNoLongerShowsLeavesTheQuery() =
        runTest {
            val state = searching("gallery")
            state.narrow { copy(calendars = setOf(SampleCalendars.personal.key, SampleCalendars.gallery.key)) }
            runCurrent()
            calendars.value =
                SampleCalendars.accounts.map { account ->
                    account.copy(calendars = account.calendars.map { it.copy(shown = it != SampleCalendars.personal) })
                }
            runCurrent()
            assertEquals(setOf(SampleCalendars.gallery.key), state.query.calendars)
            calendars.value = SampleCalendars.accounts.drop(1)
            runCurrent()
            assertEquals(emptySet<CalendarKey>(), state.query.calendars)
            assertEquals(listOf("Gallery opening"), state.titles())
        }

    @Test
    fun aPickedCalendarThatTheServerRenamedStaysPicked() =
        runTest {
            val state = searching("gallery")
            val before = SampleCalendars.personal.key
            val after = before.copy(id = "from-server")
            state.narrow { copy(calendars = setOf(before)) }
            runCurrent()
            calendars.value =
                SampleCalendars.accounts.map { account ->
                    account.copy(
                        calendars =
                            account.calendars.map {
                                if (it.key ==
                                    before
                                ) {
                                    it.copy(key = after, formerKey = before)
                                } else {
                                    it
                                }
                            },
                    )
                }
            runCurrent()
            assertEquals(setOf(after), state.query.calendars)
        }

    @Test
    fun aPickOutsideTheNewlyChosenAccountLeavesTheQuery() =
        runTest {
            val state = searching("gallery")
            state.narrow { copy(calendars = setOf(SampleCalendars.personal.key)) }
            runCurrent()
            chosen = SampleCalendars.studio
            Snapshot.sendApplyNotifications()
            runCurrent()
            assertEquals(emptySet<CalendarKey>(), state.query.calendars)
        }

    @Test
    fun picksStayUntilTheCalendarsAreRead() =
        runTest {
            val unread = MutableStateFlow<List<CalendarAccount>?>(null)
            val saved = SearchSaved(open = true, query = EventQuery(calendars = setOf(SampleCalendars.gallery.key)))
            val state = SearchState(search, unread, backgroundScope, SampleCalendars.clock, saved = saved)
            runCurrent()
            assertEquals(saved.query, state.query)
            unread.value = emptyList()
            runCurrent()
            assertTrue(state.query.blank)
        }

    @Test
    fun oldResultsStandUnderTheDaysThatWereAsked() =
        runTest {
            val state = searching("gallery")
            val before = state.days.orEmpty().map { it.date }
            state.narrow { copy(days = SampleEvents.day(30)..SampleEvents.day(31)) }
            assertEquals(before, state.days.orEmpty().map { it.date })
            runCurrent()
            assertEquals(listOf(SampleEvents.day(30)), state.days.orEmpty().map { it.date })
        }

    private fun TestScope.searching(text: String): SearchState =
        SearchState(search, calendars, backgroundScope, SampleCalendars.clock, { chosen }).also {
            it.open()
            it.type(text)
            advanceTimeBy(TYPING_PAUSE + 1.milliseconds)
            runCurrent()
        }

    private fun SearchState.titles() = results.orEmpty().map { it.title }
}
