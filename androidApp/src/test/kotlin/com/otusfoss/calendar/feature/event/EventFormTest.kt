package com.otusfoss.calendar.feature.event

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.pressBack
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
class EventFormTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val field = compose.onAllNodes(hasSetTextAction())

    private fun button(description: String) = compose.onNodeWithContentDescription(description)

    private fun text(value: String) = compose.onNodeWithText(value)

    private val start = LocalDateTime(2026, 10, 14, 17, 0)

    @Test
    fun aNewEventIsTypedAndSavedFromTheTitleOn() {
        val host = compose.showForm(EventFormHost())

        field[0].assertIsFocused()
        field[0].performTextInput("Pick up the prints")
        field[0].performImeAction()
        field[1].assertIsFocused()
        field[1].performTextInput("Atlas Print Studio")
        field[1].performImeAction()
        // With the date beside it, the bar's button speaks its label and the time.
        compose.onNodeWithContentDescription("Save,", substring = true).performClick()

        val draft = host.saves.single().first
        assertEquals("Pick up the prints", draft.title)
        assertEquals("Atlas Print Studio", draft.place)
        assertEquals(EventTime(start, LocalDateTime(2026, 10, 14, 17, 30)), draft.time)
    }

    @Test
    fun aNewStartTimeOnTheWheelMovesTheEndAlong() {
        val host = compose.showForm(EventFormHost())
        button("Start time, 17:00").performClick()
        text("17").performTouchInput { swipeUp(startY = centerY, endY = centerY - height * 3) }
        compose.waitForIdle()
        text("Set start time").performClick()
        compose.waitForIdle()

        val time = requireNotNull(host.state.form).time
        assertNotEquals(start, time.start)
        assertEquals(30.minutes, time.end.toInstant(TimeZone.UTC) - time.start.toInstant(TimeZone.UTC))
    }

    @Test
    fun allDayTakesTheTimeRowAway() {
        compose.showForm(EventFormHost())
        button("All day").performClick()
        compose.waitForIdle()

        text("Time").assertDoesNotExist()
        button("End date, Wednesday, 14 October").assertIsDisplayed()
    }

    @Test
    fun leavingAChangedFormAsksAndKeepEditingStays() {
        val host = compose.showForm(EventFormHost())
        field[0].performTextInput("Framing")
        compose.pressBack()

        text("Discard this event?").assertIsDisplayed()
        text("Keep editing").performClick()
        assertEquals(0, host.left)

        compose.pressBack()
        text("Discard").performClick()
        assertEquals(1, host.left)
    }
}
