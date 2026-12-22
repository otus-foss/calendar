package com.otusfoss.calendar.feature.search

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Where the list of results stands: at the top for something new, else where the user left it. */
@RunWith(RobolectricTestRunner::class)
class SearchResultsPlaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val scene = ScheduleScene()

    @Test
    fun aNewSearchStartsAtTheTop() {
        scrolledDownInTheResults()

        compose.runOnUiThread { scene.search.narrow { copy(days = SampleEvents.day(14)..SampleEvents.day(31)) } }
        compose.settle()

        assertEquals(0f, compose.scrolled())
    }

    @Test
    fun aNewSearchStartsAtTheTopAlsoAfterAnotherPage() {
        scrolledDownInTheResults()
        compose.tap("Back to schedule")
        leaveAndReturn()

        compose.searchFor("e")
        show()

        assertEquals(0f, compose.scrolled())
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
        compose.scrollDown()
        return compose.scrolled().also { assertNotEquals(0f, it) }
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
