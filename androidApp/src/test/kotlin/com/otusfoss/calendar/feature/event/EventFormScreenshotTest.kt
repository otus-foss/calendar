package com.otusfoss.calendar.feature.event

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The event form as the designs draw it, and in the states they leave out. */
@RunWith(RobolectricTestRunner::class)
class EventFormScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun prints(
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ): EventFormHost {
        val host = compose.showForm(EventFormHost(), theme, fontScale)
        compose.runOnIdle {
            host.state.edit { copy(title = "Pick up the prints", place = "Atlas Print Studio") }
        }
        return host
    }

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    private fun walkthrough(events: FakeEventRepository = FakeEventRepository()) =
        compose.showForm(EventFormHost(SampleEvents.walkthrough.key, events))

    @Test
    fun newEvent() {
        prints()
        compose.screenshot("new-event")
    }

    @Test
    fun editEvent() {
        walkthrough()
        compose.screenshot("edit-event")
    }

    @Test
    fun date() {
        prints()
        tap("Date, Wednesday, 14 October")
        compose.screenshot("date")
    }

    @Test
    fun startTime() {
        prints()
        tap("Start time, 17:00")
        compose.screenshot("start-time")
    }

    @Test
    fun repeat() {
        prints()
        tap("Repeat, Never")
        compose.screenshot("repeat")
    }

    @Test
    fun repeatOnWeekdays() {
        prints()
        tap("Repeat, Never")
        compose.onNodeWithText("Every week").performClick()
        compose.waitForIdle()
        compose.screenshot("repeat-weekly")
    }

    @Test
    fun reminder() {
        prints()
        tap("Reminder, 15 minutes before")
        compose.screenshot("reminder")
    }

    @Test
    fun savingASeries() {
        val series = SampleEvents.walkthrough.copy(repeats = true)
        val host = walkthrough(FakeEventRepository(listOf(series)))
        compose.runOnIdle { host.state.edit { copy(title = "Second walkthrough") } }
        compose.onNodeWithContentDescription("Save,", substring = true).performClick()
        compose.screenshot("save-repeating")
    }

    @Test
    fun leavingWithAChange() {
        prints()
        compose.pressBack()
        compose.screenshot("event-discard")
    }

    @Test
    fun allDayOverSeveralDays() {
        val host = prints()
        compose.runOnIdle {
            host.state.setAllDay(true)
            host.state.edit { endingOn(SampleEvents.day(16)) }
        }
        compose.screenshot("new-event-all-day")
    }

    @Test
    fun light() {
        prints(ThemeBase.Light)
        compose.screenshot("new-event-light")
    }

    @Test
    fun black() {
        prints(ThemeBase.Black)
        compose.screenshot("new-event-black")
    }

    @Test
    fun largeText() {
        prints(fontScale = 2f)
        compose.screenshot("new-event-large-text")
    }
}
