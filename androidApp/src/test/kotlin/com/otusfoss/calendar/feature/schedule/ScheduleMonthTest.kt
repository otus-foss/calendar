package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import kotlinx.datetime.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The shown month, on the Month view and in the open date room. */
@RunWith(RobolectricTestRunner::class)
class ScheduleMonthTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aMonthTurnedWhileTheRoomFadesStaysTurned() {
        val scene = show(ScheduleScene())
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Month").performClick()
        repeat(FADING) { compose.mainClock.advanceTimeByFrame() }

        compose.onNodeWithContentDescription("Next month").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(YearMonth(2026, 11), scene.state.ui.month)
    }

    @Test
    fun aMonthSwipeTakenBackTurnsNothing() {
        val scene = show(ScheduleScene(ScheduleView.Month))

        compose.onRoot().performTouchInput {
            val y = height * LOW
            down(Offset(width * 0.9f, y))
            moveTo(Offset(width * 0.2f, y), delayMillis = 200)
            repeat(STEPS_BACK) { moveBy(Offset(width * 0.12f, 0f), delayMillis = 10) }
            up()
        }
        compose.waitForIdle()

        assertEquals(YearMonth(2026, 10), scene.state.ui.month)
    }

    @Test
    fun theListStaysUnderTheMonthWhileItGainsAWeek() {
        val scene = show(ScheduleScene(ScheduleView.Month))
        val gap = gapUnderHeading()
        val top = heading().top
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread { scene.state.page(1) }

        repeat(TURNING) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals(gap.value, gapUnderHeading().value, HALF_DP)
        }
        // November has a sixth week, so the month did grow.
        assertTrue(heading().top > top)
    }

    private fun gapUnderHeading(): Dp {
        val row = compose.onNodeWithText("Poster design review").getUnclippedBoundsInRoot()
        return row.top - heading().bottom
    }

    /** Not the pill's Today, which shows beside another month. */
    private fun heading(): DpRect = compose.onNode(hasText("Today") and isHeading()).getUnclippedBoundsInRoot()

    @Test
    @Config(qualifiers = "w872dp-h340dp-land-420dpi")
    fun aShortWindowScrollsTheMonthWithItsEvents() {
        show(ScheduleScene(ScheduleView.Month))
        val day = hasContentDescription("Wednesday, 7 October", substring = true)
        val top = compose.onNode(day).getUnclippedBoundsInRoot().top

        compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = centerY - SCROLL) }
        compose.waitForIdle()

        assertTrue(compose.onNode(day).getUnclippedBoundsInRoot().top < top)
    }

    @Test
    fun theOpenMonthIsStillOpenWhenThePageComesBack() {
        val scene = show(ScheduleScene())
        compose.onNodeWithText("October 2026").performClick()
        compose.waitForIdle()
        compose.runOnUiThread { scene.state.show(YearMonth(2026, 11)) }
        compose.waitForIdle()
        compose.runOnUiThread { scene.away = true }
        compose.waitForIdle()

        compose.runOnUiThread { scene.away = false }
        compose.waitForIdle()

        compose.onNodeWithText("November 2026").assertIsDisplayed()
        assertEquals(YearMonth(2026, 11), scene.state.ui.month)
    }

    private fun show(scene: ScheduleScene): ScheduleScene {
        with(scene) { compose.show() }
        return scene
    }

    private companion object {
        /** Frames into the fade between two views. */
        const val FADING = 5

        /** Frames that outlast the month's change of height. */
        const val TURNING = 30
        const val HALF_DP = 0.5f
        const val STEPS_BACK = 5
        const val SCROLL = 60f
        const val LOW = 0.7f
    }
}
