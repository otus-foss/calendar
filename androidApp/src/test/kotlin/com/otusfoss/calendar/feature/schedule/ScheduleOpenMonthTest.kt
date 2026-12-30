package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.pressBack
import kotlinx.datetime.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Month view's panel, dragged open on the month's events. */
@RunWith(RobolectricTestRunner::class)
class ScheduleOpenMonthTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val fair = hasContentDescription("Thursday, 15 October, Print fair, Studio standup", substring = true)

    @Test
    fun aDragOpensTheMonthAndATappedDayClosesItOnItsList() {
        val scene = opened()
        assertTrue(isOpen())

        compose.onNode(fair).performClick()
        compose.waitForIdle()

        assertFalse(isOpen())
        assertEquals(october(15), scene.state.ui.selected)
        compose.onNodeWithText("Catalogue proofs").assertIsDisplayed()
    }

    @Test
    fun backClosesTheMonth() {
        opened()
        compose.pressBack()
        assertFalse(isOpen())
    }

    @Test
    fun theArrowsTurnTheOpenMonth() {
        val scene = opened()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.waitForIdle()
        assertEquals(YearMonth(2026, 11), scene.state.ui.month)
        compose.onNodeWithContentDescription("Show today").performClick()
        compose.waitForIdle()
        assertTrue(isOpen())
    }

    @Test
    fun anotherViewClosesTheMonth() {
        opened()
        compose.onNodeWithText("Day").performClick()
        compose.waitForIdle()
        assertTrue(cellHeight() < RESTING_CELL)
        compose.onNodeWithText("Month").performClick()
        compose.waitForIdle()
        assertFalse(isOpen())
    }

    @Test
    fun searchClosesTheMonthAndTakesItsRoom() {
        opened()
        compose.onNodeWithContentDescription("Search events").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Back to schedule").assertIsDisplayed()
        compose.pressBack()
        assertFalse(isOpen())
    }

    @Test
    @Config(qualifiers = "w872dp-h340dp-land-420dpi")
    fun aShortWindowOpensNothing() {
        with(ScheduleScene(ScheduleView.Month)) { compose.show() }
        val before = cellHeight()
        compose.dragDown(by = 0.4f)
        assertEquals(before, cellHeight(), 1f)
    }

    private fun opened(): ScheduleScene {
        val scene = ScheduleScene(ScheduleView.Month)
        with(scene) { compose.show() }
        assertFalse(isOpen())
        compose.dragDown(by = 0.4f)
        return scene
    }

    private fun isOpen(): Boolean = cellHeight() > RESTING_CELL

    /** How tall the fair's day is, in dp. */
    private fun cellHeight(): Float =
        compose
            .onNode(fair)
            .fetchSemanticsNode()
            .run { size.height / layoutInfo.density.density }

    private companion object {
        /** More than a day in the strip or the resting month. */
        const val RESTING_CELL = 90f
    }
}

/** A drag on the panel's month down [by] a share of the window. */
internal fun ComposeTestRule.dragDown(by: Float) {
    onRoot().performTouchInput {
        val from = Offset(width / 2f, height * MONTH)
        swipe(from, from + Offset(0f, height * by), durationMillis = DRAG_MILLIS)
    }
    waitForIdle()
}

private const val MONTH = 0.25f
private const val DRAG_MILLIS = 600L
