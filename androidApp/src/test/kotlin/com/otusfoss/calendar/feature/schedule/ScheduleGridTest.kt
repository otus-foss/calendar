package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the Day and 3 days grid draws and says. */
@RunWith(RobolectricTestRunner::class)
class ScheduleGridTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun threeDaysStayThreeWhileTheyFadeForTheMonth() {
        show(ScheduleScene(ScheduleView.ThreeDays))
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("Month").performClick()
        repeat(FADING) { compose.mainClock.advanceTimeByFrame() }

        compose.onNodeWithText("Fri 16").assertExists()
        compose.onNodeWithText("Wednesday, 14 October").assertDoesNotExist()
    }

    @Test
    fun aProposedBlockIsSaidToBeProposedOnce() {
        val asking = SampleEvents.all.map { if (it == SampleEvents.standup) it.copy(awaitsAnswer = true) else it }
        show(ScheduleScene(ScheduleView.Day, FakeEventRepository(asking)))

        val spoken =
            compose
                // The strip names its days' events too.
                .onNode(named("Studio standup") and !named("October"))
                .fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
                .joinToString()

        assertEquals(1, spoken.split("proposed").size - 1)
    }

    private fun named(part: String) = hasContentDescription(part, substring = true)

    private fun show(scene: ScheduleScene) = with(scene) { compose.show() }

    private companion object {
        /** Frames into the fade between two views. */
        const val FADING = 3
    }
}
