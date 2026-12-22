package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.showSheet
import com.otusfoss.calendar.screenshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
class ReminderSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val picked = mutableListOf<List<Duration>>()

    private fun show(reminders: List<Duration> = listOf(15.minutes)) =
        compose.showSheet { close -> ReminderSheet(reminders, { picked += it }, close) }

    private fun row(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun rows(): List<String> =
        compose
            .onAllNodes(isSelectable())
            .fetchSemanticsNodes()
            .map { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .joinToString { it.text }
            }

    private fun choose(label: String) {
        row(label).performScrollTo().performClick()
        done()
    }

    private fun done() {
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
    }

    @Test
    fun theChoicesStandInOrderWithTheCurrentOneSelected() {
        show()

        assertEquals(
            listOf(
                "None",
                "At start time",
                "5 minutes before",
                "15 minutes before",
                "30 minutes before",
                "1 hour before",
                "1 day before",
            ),
            rows(),
        )
        row("15 minutes before").assertIsSelected()
    }

    @Test
    fun doneReturnsTheChosenReminder() {
        show()
        choose("30 minutes before")

        assertEquals(listOf(listOf(30.minutes)), picked)
    }

    @Test
    fun noneReturnsNoReminder() {
        show()
        choose("None")

        assertEquals(listOf(emptyList<Duration>()), picked)
    }

    @Test
    fun closingWithoutDoneKeepsTheReminder() {
        show()
        row("1 day before").performClick()
        compose.onNodeWithContentDescription("Dismiss Reminder").performClick()
        compose.waitForIdle()

        assertEquals(emptyList<List<Duration>>(), picked)
    }

    @Test
    fun doneWithoutAChangeReturnsNothing() {
        show()
        done()

        assertEquals(emptyList<List<Duration>>(), picked)
    }

    @Test
    fun remindersTheAppCannotMakeStandFirstAndStay() {
        show(listOf(1.days, 15.minutes))

        assertEquals("15 minutes before and 1 more", rows().first())
        row("15 minutes before and 1 more").assertIsSelected()
        done()

        assertEquals(emptyList<List<Duration>>(), picked)
    }

    @Test
    fun reminder() {
        show()
        compose.screenshot("sheet-reminder")
    }
}
