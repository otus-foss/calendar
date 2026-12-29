package com.otusfoss.calendar.feature.schedule

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntSize
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.showInTheme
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
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun aWindowTurnedShortShowsTheMonthAboveItsEvents() {
        val window = ResizedWindow(TALL)
        showIn(window)

        turn(window, SHORT)

        compose.onNode(farDay).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp-xhdpi")
    fun aTurnKeepsAScrolledListWhereItWas() {
        // Upright but low, so the events under the month overflow.
        val window = ResizedWindow(LOWER)
        showIn(window)
        // The first event, past the day's heading.
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Today"))).performScrollToIndex(1)

        turn(window, SHORT)

        compose.onNode(farDay).assertIsNotDisplayed()
    }

    /** The page gets as short as the window says, or its rows would all fit and nothing could scroll. */
    private fun showIn(window: ResizedWindow) {
        val scene = ScheduleScene(ScheduleView.Month)
        compose.showInTheme {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                val height = with(LocalDensity.current) { window.containerSize.height.toDp() }
                Box(Modifier.wrapContentHeight(Alignment.Top).height(height)) { scene.Content() }
            }
        }
        compose.waitForIdle()
    }

    private fun turn(
        window: ResizedWindow,
        size: IntSize,
    ) {
        compose.runOnUiThread { window.containerSize = size }
        compose.waitForIdle()
    }

    private class ResizedWindow(
        size: IntSize,
    ) : WindowInfo {
        override val isWindowFocused = true
        override var containerSize by mutableStateOf(size)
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
        val TALL = IntSize(824, 1784)
        val LOWER = IntSize(824, 1000)
        val SHORT = IntSize(1784, 824)

        /** A day far from today's week, so only the whole month shows it. */
        val farDay = hasContentDescription("Wednesday, 28 October", substring = true)
    }
}
