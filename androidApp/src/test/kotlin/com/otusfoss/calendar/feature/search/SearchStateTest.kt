package com.otusfoss.calendar.feature.search

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.feature.search.presentation.SearchSaved
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.TYPING_PAUSE
import com.otusfoss.calendar.feature.search.presentation.readSearch
import com.otusfoss.calendar.feature.search.presentation.written
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStateTest {
    private val calendars = MutableStateFlow(SampleCalendars.accounts)
    private val search = LiveSearch(with = mapOf(SampleEvents.lunch.key to setOf(SamplePeople.nina)))
    private var chosen: AccountKey? = null

    private fun TestScope.state(saved: SearchSaved = SearchSaved()): SearchState =
        SearchState(search, calendars, backgroundScope, SampleCalendars.clock, { chosen }, saved)
            .also { runCurrent() }

    private fun TestScope.pause() {
        advanceTimeBy(TYPING_PAUSE + 1.milliseconds)
        runCurrent()
    }

    private fun TestScope.settleSnapshot() {
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun SearchState.titles() = results.orEmpty().map { it.title }

    private fun TestScope.searching(text: String): SearchState =
        state().also {
            it.open()
            it.type(text)
            pause()
        }

    @Test
    fun aSearchForNothingFindsNothingAndAsksNothing() =
        runTest {
            val state = state()
            state.open()
            pause()
            assertNull(state.results)
            assertTrue(search.looked.isEmpty())
            assertFalse(state.clearable)
        }

    @Test
    fun typingFastLooksOnceAfterThePause() =
        runTest {
            val state = state()
            state.open()
            "galler".indices.forEach { end ->
                state.type("galler".take(end + 1))
                advanceTimeBy(TYPING_PAUSE / 3)
            }
            assertTrue(search.looked.isEmpty())
            pause()
            assertEquals(listOf("galler"), search.looked.map { it.text })
        }

    @Test
    fun theLastResultsStayWhileNewOnesLoad() =
        runTest {
            val state = searching("gallery")
            val before = state.titles()
            state.type("gallery o")
            runCurrent()
            assertEquals(before, state.titles())
            pause()
            assertEquals(listOf("Gallery opening"), state.titles())
        }

    @Test
    fun oneEventAndNone() =
        runTest {
            val state = searching("handover")
            assertEquals(listOf("Gallery handover"), state.titles())
            state.type("galery")
            pause()
            assertEquals(emptyList<Occurrence>(), state.results)
        }

    @Test
    fun clearTakesTheTextFirstAndThenTheFilters() =
        runTest {
            val state = searching("gallery")
            state.clear()
            assertEquals("", state.query.text)
            assertTrue(state.open)
            assertNull(state.results)
            state.narrow { copy(calendars = setOf(SampleCalendars.gallery.key)) }
            runCurrent()
            assertTrue(state.clearable)
            state.clear()
            assertTrue("The search only ends with Back", state.open)
            assertTrue(state.query.blank)
            assertFalse(state.clearable)
        }

    @Test
    fun eachFilterNarrowsAloneAndTogether() =
        runTest {
            val state = state()
            state.open()
            state.narrow { copy(people = setOf(SamplePeople.nina)) }
            runCurrent()
            assertEquals(listOf("Lunch with Nina"), state.titles())
            state.narrow { copy(people = emptySet()) }
            state.narrow { copy(calendars = setOf(SampleCalendars.personal.key)) }
            runCurrent()
            assertTrue(state.results.orEmpty().all { it.calendar == SampleCalendars.personal.key })
            state.narrow { copy(calendars = emptySet()) }
            state.narrow { copy(days = SampleEvents.day(30)..SampleEvents.day(30)) }
            runCurrent()
            assertEquals(listOf("Hang the prints", "Gallery handover"), state.titles())
            state.narrow { copy(calendars = setOf(SampleCalendars.gallery.key)) }
            state.type("hand")
            pause()
            assertEquals(listOf("Gallery handover"), state.titles())
        }

    @Test
    fun aPickedFilterAnswersWithoutThePause() =
        runTest {
            val state = searching("gallery")
            state.narrow { copy(calendars = setOf(SampleCalendars.personal.key)) }
            runCurrent()
            assertEquals(listOf("Gallery opening"), state.titles())
        }

    @Test
    fun aResultDeletedWhileShownLeaves() =
        runTest {
            val state = searching("gallery")
            state.showResults()
            search.events.value -= SampleEvents.opening
            runCurrent()
            assertFalse("Gallery opening" in state.titles())
            assertTrue(state.showingResults)
        }

    @Test
    fun hiddenCalendarsAndOtherAccountsDoNotShow() =
        runTest {
            val state = searching("gallery")
            chosen = SampleCalendars.home
            val home = state(state.saved)
            assertEquals(listOf("Gallery opening"), home.titles())
            chosen = null
            calendars.value =
                calendars.value.map { account ->
                    account.copy(calendars = account.calendars.map { it.copy(shown = it != SampleCalendars.personal) })
                }
            runCurrent()
            assertFalse("Gallery opening" in state.titles())
            assertEquals(listOf("Work", "Gallery"), state.offered.flatMap { it.calendars }.map { it.name })
        }

    @Test
    fun aSeriesStandsUnderItsNextDateOnce() =
        runTest {
            val series = SampleEvents.standup.copy(repeats = true)
            search.events.value = listOf(series)
            val state = searching("standup")
            assertEquals(listOf(SampleEvents.day(14)), state.days.orEmpty().map { it.date })
            assertEquals(
                listOf(series),
                state.days
                    .orEmpty()
                    .single()
                    .events,
            )
        }

    @Test
    fun closingTheRoomShowsItsResultsOrEndsAnEmptySearch() =
        runTest {
            val state = searching("gallery")
            state.leave()
            assertTrue(state.showingResults)
            state.edit()
            assertTrue(state.roomOpen)
            state.type("")
            state.leave()
            assertFalse(state.open)
        }

    @Test
    fun aSearchForNothingPutsNoResultsOnThePage() =
        runTest {
            val state = state()
            state.open()
            state.showResults()
            assertFalse(state.showingResults)
            state.type("gallery")
            state.showResults()
            state.type("")
            assertTrue(state.roomOpen)
        }

    @Test
    fun aSearchComesBackAsItWasAndLooksAtOnce() =
        runTest {
            val state = searching("gallery")
            state.narrow { copy(people = setOf(SamplePeople.nina, SamplePeople.eli.copy(name = null))) }
            state.narrow { copy(days = SampleEvents.day(12)..SampleEvents.day(18)) }
            state.narrow { copy(calendars = setOf(SampleCalendars.work.key, SampleCalendars.personal.key)) }
            state.showResults()
            val saved = readSearch(written(state.saved))
            assertEquals(state.saved, saved)
            runCurrent()
            search.looked.clear()
            val back = state(saved)
            assertEquals(listOf(saved.query), search.looked)
            assertTrue(back.showingResults)
            assertFalse("Returning must not raise the keyboard", back.wantsKeyboard)
        }

    @Test
    fun openingAsksForTheKeyboardOnce() =
        runTest {
            val state = state()
            state.open()
            assertTrue(state.wantsKeyboard)
            state.keyboardShown()
            assertFalse(state.wantsKeyboard)
        }

    @Test
    fun peopleAreReadOnlyWhileTheSearchIsOpen() =
        runTest {
            val state = state()
            assertEquals(0, search.people.subscriptionCount.value)
            state.open()
            settleSnapshot()
            assertEquals(listOf("Nina Rossi", "Eli Baum", "Ruby Stein"), state.everyone.map { it.label })
            state.close()
            settleSnapshot()
            assertEquals(0, search.people.subscriptionCount.value)
        }

    @Test
    fun aSearchThatComesBackOpenReadsPeople() =
        runTest {
            val back = state(SearchSaved(open = true))
            assertEquals(listOf("Nina Rossi", "Eli Baum", "Ruby Stein"), back.everyone.map { it.label })
        }
}
