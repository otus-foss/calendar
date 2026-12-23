package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.sample.FakeEventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the Schedule keeps when it comes back, or loads days that are far away. */
@RunWith(RobolectricTestRunner::class)
class ScheduleReturnTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val events = SlowEventRepository()

    @Test
    fun aPageThatComesBackShowsItsEventsAtOnce() {
        val scene = show(ScheduleScene(events = events))
        leave(scene)
        events.answers.value = false

        compose.runOnUiThread { scene.away = false }
        compose.waitForIdle()

        compose.onNodeWithText("Wednesday, 14 October").assertExists()
        compose.onNodeWithText("Studio standup").assertExists()
    }

    @Test
    fun todayFromFarAwayKeepsThePageAndItsHours() {
        val scene = show(ScheduleScene(ScheduleView.Day, events))
        compose.onNode(grid).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, SCROLLED) }
        compose.waitForIdle()
        val hours = scrolled()
        compose.runOnUiThread { scene.state.select(LocalDate(2027, 1, 20)) }
        compose.waitForIdle()
        events.answers.value = false

        compose.onNodeWithText("Today").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Wednesday, 14 October").assertExists()
        events.answers.value = true
        compose.waitForIdle()
        assertEquals(hours, scrolled())
        assertNotEquals(0f, hours)
    }

    /** The hours, which unlike the date room over them take a scroll. */
    private val grid =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
            SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)

    private fun scrolled(): Float =
        compose
            .onNode(grid)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private fun show(scene: ScheduleScene): ScheduleScene {
        with(scene) { compose.show() }
        return scene
    }

    private fun leave(scene: ScheduleScene) {
        compose.runOnUiThread { scene.away = true }
        compose.waitForIdle()
    }

    /** A repository that reads on another thread: while [answers] is false, it has not answered yet. */
    private class SlowEventRepository(
        private val events: EventRepository = FakeEventRepository(),
    ) : EventRepository by events {
        val answers = MutableStateFlow(true)

        override fun occurrences(days: LocalDateRange): Flow<List<Occurrence>> =
            events.occurrences(days).onEach { answers.first { it } }
    }

    private companion object {
        const val SCROLLED = 200f
    }
}
