package com.otusfoss.calendar.feature.search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.components.SearchEvents
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val search =
        LiveSearch(
            // The shared month's filler events are not in the search's pictures.
            SampleEvents.all.filterNot { it.title.endsWith(" time") },
            with =
                mapOf(
                    SampleEvents.walkthrough.key to setOf(SamplePeople.nina),
                    SampleEvents.opening.key to setOf(SamplePeople.nina, SamplePeople.mara),
                ),
        )
    private val opened = mutableListOf<Occurrence>()
    private lateinit var state: SearchState

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ) {
        compose.showInTheme(theme) {
            val scope = rememberCoroutineScope()
            state =
                remember {
                    SearchState(search, MutableStateFlow(SampleCalendars.accounts), scope, SampleCalendars.clock)
                }
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                SearchFrame(state, SearchEvents({ opened += it }) { listOf(UiAction("Delete event") {}) })
            }
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.waitForIdle()
    }

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        settle()
    }

    private fun press(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    private fun search(text: String) {
        tap("Search events")
        compose.onNode(hasSetTextAction() and hasContentDescription("Search events")).performTextInput(text)
        settle()
    }

    @Test
    fun openBeforeAnythingIsAsked() {
        show()
        tap("Search events")
        compose.onNodeWithText("People").assertExists()
        compose.onNodeWithContentDescription("Close search").assertDoesNotExist()
        compose.screenshot("search-open")
    }

    @Test
    fun resultsGoFromTheRoomToThePageAndOpenAnEvent() {
        show()
        search("gallery")
        compose.screenshot("search-results")
        tap("Show 4 events")
        assertTrue(state.showingResults)
        compose.screenshot("search-shown")
        press("Gallery opening")
        assertEquals(listOf(SampleEvents.opening), opened)
    }

    @Test
    fun nothingFoundSaysSoAndCannotBeShown() {
        show()
        search("dentist")
        compose.onNodeWithText("No matching events").assertExists()
        compose.screenshot("search-none")
        tap("Show 0 events")
        assertFalse(state.showingResults)
    }

    @Test
    fun theCrossClearsTheTextAndThenClosesTheSearch() {
        show()
        search("gallery")
        tap("Clear search")
        assertTrue(state.open)
        assertEquals("", state.query.text)
    }

    @Test
    fun backClosesTheWholeSearch() {
        show()
        search("gallery")
        tap("Show 4 events")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        assertFalse(state.open)
        compose.onNodeWithText("Gallery opening").assertDoesNotExist()
    }

    @Test
    fun aPickedPersonNamesTheirPillAndNarrowsTheResults() {
        show()
        search("gallery")
        press("People")
        compose.screenshot("search-people-sheet")
        press("Nina Rossi")
        tap("Done")
        compose.onNodeWithContentDescription("People: Nina Rossi").assertExists()
        compose.onNodeWithContentDescription("Show 2 events").assertExists()
    }

    @Test
    fun theDateSheetOffersComingDays() {
        show()
        search("gallery")
        press("Date")
        press("This month")
        tap("Done")
        compose.onNodeWithText("This month").assertExists()
    }

    @Test
    fun theDateSheetOpensOnThePickedDays() {
        show()
        search("gallery")
        // Days of a past year, so the picture does not change with the real date the picker reads.
        compose.runOnUiThread { state.narrow { copy(days = LocalDate(2024, 3, 4)..LocalDate(2024, 3, 15)) } }
        settle()
        compose.onNodeWithText("2024", substring = true).performClick()
        settle()
        compose.screenshot("search-date-sheet")
    }

    @Test
    fun pickedCalendarsNameTheirPill() {
        show()
        search("gallery")
        press("Calendars")
        compose.screenshot("search-calendars-sheet")
        press("Gallery")
        tap("Done")
        compose.onNodeWithContentDescription("Show 3 events").assertExists()
        compose.runOnUiThread {
            state.narrow { copy(people = setOf(SamplePeople.nina, SamplePeople.mara)) }
            state.narrow { copy(days = SampleEvents.day(12)..SampleEvents.day(31)) }
        }
        settle()
        compose.screenshot("search-pills-set")
    }

    @Test
    fun holdingAResultOffersItsActions() {
        show()
        search("gallery")
        compose.onNodeWithText("Gallery handover").performTouchInput { longClick() }
        settle()
        compose.onNodeWithText("Delete event").assertExists()
    }

    @Test
    fun aLongQueryStaysInItsField() {
        show()
        search("gallery opening with the printers and everyone who helped to hang the prints")
        compose.screenshot("search-long-query")
    }

    @Test
    fun largeTextKeepsTheResultsReadable() {
        show(fontScale = 2f)
        search("gallery")
        compose.screenshot("search-results-large-text")
    }

    @Test
    fun resultsInTheLightTheme() {
        show(ThemeBase.Light)
        search("gallery")
        compose.screenshot("search-results-light")
    }
}

/** Longer than the pause while typing and every motion of the panel. */
private const val SETTLE_MILLIS = 2_000L
