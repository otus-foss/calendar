package com.otusfoss.calendar.feature.search

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Where the list of results stands: at what is coming for something new, else where the user left it. */
@RunWith(RobolectricTestRunner::class)
class SearchResultsPlaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val scene = ScheduleScene()

    @Test
    fun aNewSearchStartsAtTodayWithWhatIsOverAboveIt() {
        with(scene) { compose.show() }
        compose.searchFor("e")
        show()

        val today = compose.onNodeWithText("Wednesday, 14 October").getUnclippedBoundsInRoot().top
        assertTrue(today < compose.onNodeWithText("Coffee with Eli").getUnclippedBoundsInRoot().top)
        assertNotEquals(0f, compose.scrolled())
        compose.onNodeWithText("Tuesday, 13 October").assertIsNotDisplayed()
    }

    @Test
    fun aNewSearchStartsOver() {
        scrolledDownInTheResults()

        compose.runOnUiThread { scene.search.narrow { copy(days = SampleEvents.day(14)..SampleEvents.day(31)) } }
        compose.settle()

        assertEquals(0f, compose.scrolled())
    }

    @Test
    fun aNewSearchStartsOverAlsoAfterAnotherPage() {
        val left = scrolledDownInTheResults()
        compose.tap("Back to schedule")
        leaveAndReturn()

        compose.searchFor("e")
        show()

        assertTrue(compose.scrolled() < left)
        compose.onNodeWithText("Wednesday, 14 October").assertIsDisplayed()
    }

    @Test
    fun aSearchThatComesBackKeepsItsPlace() {
        val before = scrolledDownInTheResults()

        leaveAndReturn()

        assertEquals(before, compose.scrolled())
    }

    /** Shows more results than fit, scrolls them, and returns where they stand. */
    private fun scrolledDownInTheResults(): Float {
        with(scene) { compose.show(fontScale = 2f) }
        compose.searchFor("e")
        show()
        val start = compose.scrolled()
        compose.scrollDown()
        return compose.scrolled().also { assertNotEquals(start, it) }
    }

    private fun leaveAndReturn() {
        compose.runOnUiThread { scene.away = true }
        compose.settle()
        compose.runOnUiThread { scene.away = false }
        compose.settle()
    }

    /** Puts the results on the page, as the Show button does, however many there are. */
    private fun show() {
        compose.runOnUiThread { scene.search.showResults() }
        compose.settle()
    }
}
