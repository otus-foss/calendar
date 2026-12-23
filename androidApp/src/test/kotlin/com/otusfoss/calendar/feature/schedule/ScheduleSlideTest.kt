package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the Schedule's pages show while they slide, and where they stand after. */
@RunWith(RobolectricTestRunner::class)
class ScheduleSlideTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aTouchThatStopsASlideEarlyLeavesPageAndDayTheSame() {
        val scene = show(ScheduleScene())
        compose.mainClock.autoAdvance = false
        compose.onNode(hasContentDescription("Thursday, 15 October", substring = true)).performClick()
        frames(EARLY)

        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * LOW))
            up()
        }
        settle()

        assertEquals(october(14), scene.state.ui.selected)
        compose.onNodeWithText("Wednesday, 14 October").assertIsDisplayed()
    }

    @Test
    fun aSecondDayPickedDuringASlideIsTheOneThatStays() {
        val scene = show(ScheduleScene())
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { scene.state.select(october(15)) }
        frames(EARLY)

        compose.runOnUiThread { scene.state.select(october(16)) }
        settle()

        assertEquals(october(16), scene.state.ui.selected)
        compose.onNodeWithText("Friday, 16 October").assertIsDisplayed()
    }

    @Test
    fun aThreeDayMoveByOneDaySlidesOnWithoutGoingBackFirst() {
        val scene = show(ScheduleScene(ScheduleView.ThreeDays))
        compose.runOnUiThread { scene.state.select(october(15)) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread { scene.state.select(october(16)) }
        eachFrame { compose.onNodeWithText("13 to 15 October").assertDoesNotExist() }
        settle()
        compose.onNodeWithText("16 to 18 October").assertIsDisplayed()
    }

    @Test
    fun aSwipeAfterAOneDayMovePagesFromTheNewDays() {
        val scene = show(ScheduleScene(ScheduleView.ThreeDays))
        compose.runOnUiThread { scene.state.select(october(15)) }
        compose.waitForIdle()

        swipePage(from = FAR, to = NEAR)
        compose.onNodeWithText("18 to 20 October").assertIsDisplayed()

        swipePage(from = NEAR, to = FAR)
        compose.onNodeWithText("15 to 17 October").assertIsDisplayed()
        assertEquals(october(15), scene.state.ui.selected)
    }

    @Test
    fun aViewComesBackOnTheSelectedDayWithoutSliding() {
        val scene = show(ScheduleScene())
        compose.onNodeWithText("Day").performClick()
        // The agenda is gone before the day changes, so it keeps the page it had.
        compose.waitForIdle()
        compose.runOnUiThread { scene.state.select(october(15)) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("Agenda").performClick()

        eachFrame { compose.onNodeWithText("Wednesday, 14 October").assertDoesNotExist() }
    }

    private fun show(scene: ScheduleScene): ScheduleScene {
        with(scene) { compose.show() }
        return scene
    }

    private fun frames(count: Int) = repeat(count) { compose.mainClock.advanceTimeByFrame() }

    /** Runs [check] on every frame of a slide. */
    private fun eachFrame(check: () -> Unit) =
        repeat(SLIDE) {
            frames(1)
            check()
        }

    private fun settle() {
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun swipePage(
        from: Float,
        to: Float,
    ) {
        compose.onRoot().performTouchInput {
            swipe(
                Offset(width * from, height * LOW),
                Offset(width * to, height * LOW),
            )
        }
        compose.waitForIdle()
    }

    private companion object {
        /** Frames that take a slide less than halfway. */
        const val EARLY = 3

        /** More frames than a slide takes. */
        const val SLIDE = 30
        const val FAR = 0.9f
        const val NEAR = 0.1f
        const val LOW = 0.7f
    }
}
