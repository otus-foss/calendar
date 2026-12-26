package com.otusfoss.calendar.feature.search

import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real search on the real Schedule: what it leaves of the view behind it. */
@RunWith(RobolectricTestRunner::class)
class SearchOnScheduleTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun searchOpensFromTheOpenDateRoom() {
        val scene = show(searchScene())
        compose.press("October 2026")

        compose.tap("Search events")

        assertTrue(scene.search.open)
        compose.onNodeWithText("People").assertExists()
        compose.onNode(hasContentDescription("Saturday, 31 October", substring = true)).assertDoesNotExist()
    }

    @Test
    fun everyViewComesBackAfterItsResults() {
        val scene = show(searchScene())

        ScheduleView.entries.forEach { view ->
            compose.runOnUiThread { scene.state.open(view) }
            compose.settle()
            showGallery()

            compose.tap("Back to schedule")

            assertEquals(view, scene.state.ui.view)
            compose.onNodeWithContentDescription("Open navigation").assertExists()
            compose.onNodeWithContentDescription("Show 4 events").assertDoesNotExist()
        }
    }

    @Test
    fun theGridKeepsItsHourUnderShownResults() {
        keepsItsPlace(ScheduleView.Day)
    }

    @Test
    fun theListKeepsItsPlaceUnderShownResults() {
        // Large text, so the day's events do not all fit.
        keepsItsPlace(ScheduleView.Agenda, fontScale = 2f)
    }

    @Test
    fun anOpenedResultComesBackToTheResultsAndTheViewBehindThemKeepsItsPlace() {
        val scene = show(searchScene(ScheduleView.Day))
        compose.scrollDown()
        val before = compose.scrolled()
        showGallery()
        compose.press("Gallery opening")
        assertEquals(listOf(SampleEvents.opening), scene.opened)

        compose.runOnUiThread { scene.away = true }
        compose.settle()
        compose.runOnUiThread { scene.away = false }
        compose.settle()

        compose.onNodeWithText("Gallery opening").assertExists()
        assertTrue(scene.search.showingResults)
        compose.tap("Back to schedule")
        assertEquals(before, compose.scrolled())
    }

    @Test
    fun shownResultsSurviveARecreationWithTheViewBehindThem() {
        val scene = searchScene(ScheduleView.Day)
        // The activity starts with the app's own content, which the tester takes the place of.
        compose.runOnUiThread { compose.activity.findViewById<ViewGroup>(android.R.id.content).removeAllViews() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            OtusTheme(ThemeChoice(ThemeBase.Otus).palette) { scene.Content() }
        }
        compose.scrollDown()
        val before = compose.scrolled()
        showGallery()

        restoration.emulateSavedInstanceStateRestore()
        compose.settle()

        compose.onNodeWithText("Gallery opening").assertExists()
        compose.tap("Back to schedule")
        assertEquals(before, compose.scrolled())
    }

    @Test
    fun clearingShownResultsPutsTheCursorBackInTheField() {
        val scene = show(searchScene())
        showGallery()
        compose.searchField().assertIsNotFocused()

        compose.tap("Clear search")

        compose.searchField().assertIsFocused()
        assertTrue(scene.search.roomOpen)
    }

    @Test
    fun aTapOnTheFieldOverShownResultsBringsTheRoomBack() {
        val scene = show(searchScene())
        showGallery()

        compose.searchField().performTouchInput { click() }
        compose.settle()

        assertTrue(scene.search.roomOpen)
        assertEquals("gallery", scene.search.query.text)
    }

    @Test
    fun overShownResultsThePanelDoesNotDragOpen() {
        show(searchScene())
        showGallery()

        // A drag that starts on the chevron moves the panel, as one anywhere on it does.
        compose.onNodeWithContentDescription("Back to schedule").performTouchInput {
            swipe(center, center + Offset(0f, height * FAR_DOWN))
        }
        compose.settle()

        // An open room would list the matches and their days above the page, with no button to show them.
        compose.onAllNodesWithText("Wednesday, 14 October").assertCountEquals(1)
    }

    @Test
    fun theOpenRoomLeavesNothingOfTheViewInSight() {
        show(searchScene())

        compose.searchFor("galery")

        // Only the room's list is drawn; the view's would show as a sliver between the room and the button.
        val drawn = compose.onAllNodes(scrollsDown).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        assertEquals(1, drawn.size)
    }

    @Test
    fun aPinchOverShownResultsLeavesTheViewAlone() {
        val scene = show(searchScene(ScheduleView.ThreeDays))
        showGallery()

        compose.onRoot().performTouchInput {
            val apart = width.toFloat() / SPREAD
            pinch(
                start0 = center - Offset(apart / 2, 0f),
                end0 = center - Offset(apart * 2, 0f),
                start1 = center + Offset(apart / 2, 0f),
                end1 = center + Offset(apart * 2, 0f),
            )
        }
        compose.settle()

        assertEquals(ScheduleView.ThreeDays, scene.state.ui.view)
    }

    private fun keepsItsPlace(
        view: ScheduleView,
        fontScale: Float = 1f,
    ) {
        val scene = searchScene(view)
        with(scene) { compose.show(fontScale = fontScale) }
        val atStart = compose.scrolled()
        // To the end, where a view that comes back taller than before cannot keep its place.
        repeat(SWIPES) { compose.scrollDown() }
        val before = compose.scrolled()
        assertNotEquals(atStart, before)
        showGallery()

        compose.tap("Back to schedule")

        assertFalse(scene.search.open)
        assertEquals(before, compose.scrolled())
    }

    private fun showGallery() {
        compose.searchFor("gallery")
        compose.tap("Show 4 events")
    }

    private fun show(scene: ScheduleScene): ScheduleScene {
        with(scene) { compose.show() }
        return scene
    }

    private companion object {
        const val SPREAD = 6
        const val SWIPES = 3

        /** How far down the drag goes, in heights of the chevron it starts on. */
        const val FAR_DOWN = 10f
    }
}
