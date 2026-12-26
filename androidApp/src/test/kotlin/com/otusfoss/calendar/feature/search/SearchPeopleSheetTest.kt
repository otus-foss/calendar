package com.otusfoss.calendar.feature.search

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.sample.SamplePeople
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The People sheet before, as, and after everyone the user has events with is read. */
@RunWith(RobolectricTestRunner::class)
class SearchPeopleSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val found = LiveSearch(people = null)

    private fun openSheet() {
        with(ScheduleScene(found = found)) { compose.show() }
        compose.tap("Search events")
        compose.press("People")
    }

    private fun arrive(people: List<Person>) {
        compose.runOnUiThread { found.met.value = people }
    }

    @Test
    fun nothingIsSaidUntilPeopleAreRead() {
        openSheet()
        compose.onNodeWithText("No people yet").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Search people")).performTextInput("nin")
        compose.settle()
        compose.onNodeWithText("No matches").assertDoesNotExist()

        arrive(listOf(SamplePeople.nina, SamplePeople.eli))
        compose.settle()
        compose.onNodeWithText("Nina Rossi").assertExists()
        compose.onNodeWithText("Eli Baum").assertDoesNotExist()
    }

    @Test
    fun aListKnownToBeEmptySaysSo() {
        openSheet()
        arrive(emptyList())
        compose.settle()
        compose.onNodeWithText("No people yet").assertExists()
    }

    @Test
    fun theSheetGrowsToItsListWithoutAJump() {
        openSheet()
        compose.mainClock.autoAdvance = false
        val before = top()
        arrive(listOf(SamplePeople.nina, SamplePeople.eli, SamplePeople.ruby))
        val tops = List(FRAMES) { top().also { compose.mainClock.advanceTimeByFrame() } }

        val steps = (listOf(before) + tops).zipWithNext { above, below -> above - below }
        assertTrue("It only rises: $steps", steps.all { it >= 0f })
        assertTrue("No frame takes most of the way: $steps", steps.max() < steps.sum() / 2)
        assertEquals("It has come to rest", 0f, steps.last(), 0f)
    }

    /** Where the sheet's header stands. */
    private fun top(): Float {
        val done = compose.onNodeWithText("Done").fetchSemanticsNode()
        return done.positionInRoot.y
    }

    private companion object {
        const val FRAMES = 60
    }
}
