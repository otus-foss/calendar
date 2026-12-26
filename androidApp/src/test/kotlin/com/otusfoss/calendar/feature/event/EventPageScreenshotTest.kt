package com.otusfoss.calendar.feature.event

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.minutes

/** The event page as the designs draw it, and in the states they leave out. */
@RunWith(RobolectricTestRunner::class)
class EventPageScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val walkthrough = SampleEvents.walkthrough
    private val readOnlyAccounts =
        SampleCalendars.accounts.map { account ->
            account.copy(calendars = account.calendars.map { it.copy(access = CalendarAccess()) })
        }

    private fun show(
        host: EventPageHost,
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ) = compose.showInTheme(theme) {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density) { host.Page() }
    }

    private fun picture(
        name: String,
        host: EventPageHost = EventPageHost(walkthrough),
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
    ) {
        show(host, theme, fontScale)
        compose.screenshot(name)
    }

    @Test
    fun details() = picture("event-details")

    @Test
    fun overlapping() =
        picture("event-details-overlap", EventPageHost(SampleEvents.clientCall, others = listOf(walkthrough)))

    @Test
    fun invitesSent() {
        val moved =
            walkthrough.copy(
                time = EventTime(LocalDateTime(2026, 10, 14, 10, 15), LocalDateTime(2026, 10, 14, 11, 15)),
            )
        val host =
            EventPageHost(
                moved,
                details =
                    EventDetails(
                        moved,
                        reminders = listOf(15.minutes),
                        people = listOf(Attendee(SamplePeople.nina), Attendee(SamplePeople.eli)),
                    ),
            )
        show(host)
        // Toasts count their time in frames, which only pass when the test says so.
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { host.toasts.show(ToastMessage("Invites sent")) }
        // The toast has to reach the composition before the clock moves it in.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Invites sent").assertIsDisplayed()
        compose.screenshot("invites-sent")
    }

    @Test
    fun deletingASeries() {
        val standup = SampleEvents.standup.copy(repeats = true)
        val weekdays = Repeat.Weekly(DayOfWeek.entries.take(5).toSet())
        show(EventPageHost(standup, details = EventDetails(standup, repeat = weekdays, reminders = listOf(15.minutes))))
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.screenshot("delete-repeating")
    }

    @Test
    fun readOnly() =
        picture(
            "event-read-only",
            EventPageHost(
                walkthrough.copy(access = EventAccess(edit = false)),
                calendars = FakeCalendarRepository(readOnlyAccounts),
            ),
        )

    @Test
    fun wholeDays() = picture("event-whole-days", EventPageHost(SampleEvents.printFair))

    @Test
    fun longTitleAndPlace() =
        picture(
            "event-long-texts",
            EventPageHost(
                walkthrough.copy(
                    title = "Exhibition walkthrough with the printers, the framers and the two lenders",
                    place = "West Gallery, Room 2, behind the loading dock at Hinterhofstrasse 112, 8005 Zurich",
                ),
            ),
        )

    @Test
    fun light() = picture("event-details-light", theme = ThemeBase.Light)

    @Test
    fun black() = picture("event-details-black", theme = ThemeBase.Black)

    @Test
    fun largeText() = picture("event-details-large-text", fontScale = 2f)
}
