package com.otusfoss.calendar.feature.search

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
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

    private val scene =
        searchScene(
            with =
                mapOf(
                    SampleEvents.walkthrough.key to setOf(SamplePeople.nina),
                    SampleEvents.opening.key to setOf(SamplePeople.nina, SamplePeople.ruby),
                ),
        )
    private val state: SearchState get() = scene.search

    private fun show(
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ) = with(scene) { compose.show(theme, fontScale) }

    @Test
    fun openBeforeAnythingIsAsked() {
        show()
        compose.tap("Search events")
        compose.onNodeWithText("People").assertExists()
        compose.onNodeWithContentDescription("Clear filters").assertDoesNotExist()
        compose.screenshot("search-open")
    }

    @Test
    fun resultsGoFromTheRoomToThePageAndOpenAnEvent() {
        show()
        compose.searchFor("gallery")
        compose.screenshot("search-results")
        compose.tap("Show 4 events")
        assertTrue(state.showingResults)
        compose.screenshot("search-shown")
        compose.press("Gallery opening")
        assertEquals(listOf(SampleEvents.opening), scene.opened)
    }

    @Test
    fun nothingFoundSaysSoAndCannotBeShown() {
        show()
        compose.searchFor("galery")
        compose.onNodeWithText("No matching events").assertExists()
        compose.screenshot("search-none")
        compose.tap("Show 0 events")
        assertFalse(state.showingResults)
    }

    @Test
    fun theCrossClearsTheTextAndThenClosesTheSearch() {
        show()
        compose.searchFor("gallery")
        compose.tap("Clear search")
        assertTrue(state.open)
        assertEquals("", state.query.text)
    }

    @Test
    fun backClosesTheWholeSearch() {
        show()
        compose.searchFor("gallery")
        compose.tap("Show 4 events")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle()
        assertFalse(state.open)
        compose.onNodeWithText("Gallery opening").assertDoesNotExist()
    }

    @Test
    fun aPickedPersonNamesTheirPillAndNarrowsTheResults() {
        show()
        compose.searchFor("gallery")
        compose.press("People")
        compose.screenshot("search-people-sheet")
        compose.press("Nina Rossi")
        compose.press("Done")
        compose.onNodeWithContentDescription("People: Nina Rossi").assertExists()
        compose.onNodeWithContentDescription("Show 2 events").assertExists()
    }

    @Test
    fun aPickSurvivesAnAddressThatIsNowWrittenDifferently() {
        show()
        compose.searchFor("gallery")
        val capitalized = SamplePeople.nina.copy(email = SamplePeople.nina.email.uppercase())
        compose.runOnUiThread { state.narrow { copy(people = setOf(capitalized)) } }
        compose.settle()
        compose.tap("People: Nina Rossi")
        compose.press("Done")
        assertEquals(listOf(SamplePeople.nina), state.query.people.toList())
    }

    @Test
    fun thePeopleSheetBuildsOnlyTheRowsThatFitOnIt() {
        val guests = List(MANY) { Person("guest$it@example.test", "Guest $it") }
        with(ScheduleScene(found = LiveSearch(people = guests))) { compose.show() }
        compose.searchFor("gallery")
        compose.press("People")
        compose.onNodeWithText("Guest 0").assertExists()
        compose.onNodeWithText("Guest ${MANY - 1}").assertDoesNotExist()
    }

    @Test
    fun theDateSheetOffersComingDays() {
        show()
        compose.searchFor("gallery")
        compose.press("Date")
        compose.press("This month")
        compose.press("Done")
        compose.onNodeWithText("This month").assertExists()
    }

    @Test
    fun theDateSheetOpensOnThePickedDays() {
        show()
        compose.searchFor("gallery")
        // Days of a past year, so the picture does not change with the real date the picker reads.
        compose.runOnUiThread { state.narrow { copy(days = LocalDate(2024, 3, 4)..LocalDate(2024, 3, 15)) } }
        compose.settle()
        compose.onNodeWithText("2024", substring = true).performClick()
        compose.settle()
        compose.screenshot("search-date-sheet")
    }

    @Test
    fun pickedCalendarsNameTheirPill() {
        show()
        compose.searchFor("gallery")
        compose.press("Calendars")
        compose.screenshot("search-calendars-sheet")
        compose.press("Gallery")
        compose.press("Done")
        compose.onNodeWithContentDescription("Show 3 events").assertExists()
        compose.runOnUiThread {
            state.narrow { copy(people = setOf(SamplePeople.nina, SamplePeople.ruby)) }
            state.narrow { copy(days = SampleEvents.day(12)..SampleEvents.day(31)) }
        }
        compose.settle()
        compose.screenshot("search-pills-set")
    }

    @Test
    fun holdingAResultOffersItsActions() {
        show()
        compose.searchFor("gallery")
        compose.onNodeWithText("Gallery handover").performTouchInput { longClick() }
        compose.settle()
        compose.onNodeWithText("Delete").assertExists()
    }

    @Test
    fun aLongQueryStaysInItsField() {
        show()
        compose.searchFor("gallery opening with the printers and everyone who helped to hang the prints")
        compose.screenshot("search-long-query")
    }

    @Test
    fun largeTextKeepsTheResultsReadable() {
        show(fontScale = 2f)
        compose.searchFor("gallery")
        compose.screenshot("search-results-large-text")
    }

    @Test
    fun resultsInTheLightTheme() {
        show(ThemeBase.Light)
        compose.searchFor("gallery")
        compose.screenshot("search-results-light")
    }

    private companion object {
        const val MANY = 500
    }
}
