package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.pickFromHeld
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Schedule's main paths: picking and paging days, the pill, the bar, and the events. */
@RunWith(RobolectricTestRunner::class)
class ScheduleScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aDayTappedInTheWeekStripShows() {
        val scene = show(ScheduleScene())

        compose.onNode(hasContentDescription("Thursday, 15 October", substring = true)).performClick()

        compose.onNodeWithText("Thursday, 15 October").assertExists()
        assertEquals(october(15), scene.state.ui.selected)
    }

    @Test
    fun aSwipeMovesTheAgendaByADay() {
        val scene = show(ScheduleScene())

        swipePageLeft()

        assertEquals(october(15), scene.state.ui.selected)
    }

    @Test
    fun aSwipeMovesThreeDaysByThree() {
        val scene = show(ScheduleScene(ScheduleView.ThreeDays))

        swipePageLeft()

        assertEquals(october(17), scene.state.ui.selected)
        compose.onNodeWithText("Mon 19").assertExists()
    }

    @Test
    fun aSwipeUnderTheMonthTurnsItAndKeepsTheDay() {
        val scene = show(ScheduleScene(ScheduleView.Month))

        swipePageLeft()

        compose.onNodeWithText("November 2026").assertExists()
        assertEquals(october(14), scene.state.ui.selected)
    }

    @Test
    fun thePillStepsFromTheWeekToTheMonthAndTheYear() {
        show(ScheduleScene())

        compose.onNodeWithText("October 2026").performClick()
        compose.onNode(hasContentDescription("Saturday, 31 October", substring = true)).assertExists()

        compose.onNodeWithText("October 2026").performClick()
        compose.onNodeWithText("2026").assertExists()
    }

    @Test
    fun nothingOfTheViewShowsUnderTheOpenYear() {
        show(ScheduleScene())
        compose.onNodeWithText("Wednesday, 14 October").assertIsDisplayed()

        repeat(2) { compose.onNodeWithText("October 2026").performClick() }
        compose.onNodeWithText("Wednesday, 14 October").assertIsNotDisplayed()

        compose.pressBack()
        compose.onNodeWithText("Wednesday, 14 October").assertIsDisplayed()
    }

    @Test
    fun todayShowsOnlyAwayFromTodayAndLeadsBack() {
        val scene = show(ScheduleScene())
        compose.onNodeWithText("Today").assertDoesNotExist()

        compose.runOnUiThread { scene.state.select(october(17)) }
        compose.onNodeWithText("Today").performClick()

        assertEquals(october(14), scene.state.ui.selected)
    }

    @Test
    fun theBarSwitchesTheViewAndStartsAnEvent() {
        val scene = show(ScheduleScene())

        compose.onNodeWithText("3 days").performClick()
        compose.onNodeWithText("Fri 16").assertExists()
        compose.onNodeWithContentDescription("New event").performClick()

        assertEquals(ScheduleView.ThreeDays, scene.settings.settings.value.view)
        assertEquals(listOf("new 2026-10-14T14:00"), scene.asked)
    }

    @Test
    fun spreadingTwoFingersOnTheMonthOpensThreeDays() {
        val scene = show(ScheduleScene(ScheduleView.Month))

        compose.onRoot().performTouchInput {
            val apart = width.toFloat() / SPREAD
            pinch(
                start0 = center - Offset(apart / 2, 0f),
                end0 = center - Offset(apart * 2, 0f),
                start1 = center + Offset(apart / 2, 0f),
                end1 = center + Offset(apart * 2, 0f),
            )
        }
        compose.waitForIdle()

        assertEquals(ScheduleView.ThreeDays, scene.state.ui.view)
    }

    @Test
    fun holdingAnEmptyTimeStartsAnEventThere() {
        val scene = show(ScheduleScene(ScheduleView.Day))
        compose.runOnUiThread { scene.state.select(october(17)) }
        compose.waitForIdle()

        compose.onRoot().performTouchInput { longClick(center) }
        compose.waitForIdle()

        assertTrue(scene.asked.single().startsWith("new 2026-10-17T"))
    }

    @Test
    fun aTapOnAnEventOpensIt() {
        val scene = show(ScheduleScene())

        compose.onNodeWithText("Studio standup").performClick()

        assertEquals(listOf("open ${SampleEvents.standup.key.event.id}"), scene.asked)
    }

    @Test
    fun holdingAnEventLiftsItAndOffersItsActions() {
        show(ScheduleScene())

        compose.onNodeWithText("Studio standup").performTouchInput { longClick() }
        compose.onAllNodesWithText("Studio standup").assertCountEquals(2)
        compose.pickFromHeld("Delete")

        compose.onNodeWithText("Studio standup").assertDoesNotExist()
    }

    @Test
    fun aPullAnywhereOnAnEmptyDaySyncs() {
        val scene = show(ScheduleScene())
        compose.runOnUiThread { scene.state.select(october(17)) }
        compose.waitForIdle()

        // Beside the empty state's icon and text, not on them.
        compose.onRoot().performTouchInput {
            swipe(Offset(width * BESIDE, height * PULL_FROM), Offset(width * BESIDE, height * PULL_TO))
        }
        compose.waitForIdle()

        assertEquals(listOf("refresh"), scene.asked)
    }

    @Test
    fun searchOpensFromTheHeaderAndBackClosesIt() {
        val scene = show(ScheduleScene())

        compose.onNodeWithContentDescription("Search events").performClick()
        compose.onNodeWithText("People").assertExists()
        assertTrue(scene.search.open)

        compose.pressBack()

        compose.onNodeWithText("People").assertDoesNotExist()
        compose.onNodeWithContentDescription("Open navigation").assertExists()
    }

    @Test
    fun aWarningThatTheEventsMayBeBehindIsReadOutWhenItAppears() {
        show(ScheduleScene(status = SyncStatus(loaded = true, problem = SyncProblem.Offline)))

        val region = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        compose.onNodeWithText("Couldn't reach the server.").assert(region)
    }

    private fun show(scene: ScheduleScene): ScheduleScene {
        with(scene) { compose.show() }
        return scene
    }

    /** A swipe on the page, below the panel and above the bar. */
    private fun swipePageLeft() {
        compose.onRoot().performTouchInput {
            swipe(
                Offset(right * FROM, centerY * LOW),
                Offset(right * TO, centerY * LOW),
            )
        }
        compose.waitForIdle()
    }

    private companion object {
        const val SPREAD = 6
        const val FROM = 0.9f
        const val TO = 0.1f
        const val LOW = 1.4f
        const val BESIDE = 0.1f
        const val PULL_FROM = 0.6f
        const val PULL_TO = 0.85f
    }
}
