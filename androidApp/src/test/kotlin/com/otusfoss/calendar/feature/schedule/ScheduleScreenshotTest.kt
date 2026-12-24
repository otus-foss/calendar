package com.otusfoss.calendar.feature.schedule

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One picture per design picture of the Schedule, and its other states. */
@RunWith(RobolectricTestRunner::class)
class ScheduleScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun agenda() = shot("schedule-agenda", ScheduleScene())

    @Test
    fun agendaEmpty() = shot("schedule-agenda-empty", ScheduleScene()) { state.select(october(17)) }

    @Test
    fun agendaMonthOpen() = shot("schedule-agenda-month-open", ScheduleScene()) { tapPill() }

    @Test
    fun agendaYearOpen() =
        shot("schedule-agenda-year-open", ScheduleScene()) {
            tapPill()
            tapPill()
        }

    @Test
    fun eventHeld() = shot("schedule-event-held", ScheduleScene()) { hold() }

    @Test
    fun eventHeldLight() = shot("schedule-event-held-light", ScheduleScene(), ThemeBase.Light) { hold() }

    @Test
    fun day() = shot("schedule-day", ScheduleScene(ScheduleView.Day))

    @Test
    fun threeDays() = shot("schedule-three-days", ScheduleScene(ScheduleView.ThreeDays))

    @Test
    fun agendaDeclined() = shot("schedule-agenda-declined", declined(ScheduleView.Agenda))

    @Test
    fun agendaDeclinedLight() = shot("schedule-agenda-declined-light", declined(ScheduleView.Agenda), ThemeBase.Light)

    @Test
    fun dayDeclined() = shot("schedule-day-declined", declined(ScheduleView.Day))

    @Test
    fun threeDaysDeclinedLight() =
        shot("schedule-three-days-declined-light", declined(ScheduleView.ThreeDays), ThemeBase.Light)

    @Test
    fun monthUpcoming() = shot("schedule-month-upcoming", ScheduleScene(ScheduleView.Month))

    @Test
    fun monthDaySelected() =
        shot("schedule-month-day-selected", ScheduleScene(ScheduleView.Month)) { state.pickInMonth(october(24)) }

    @Test
    fun monthOpen() = shot("schedule-month-open", ScheduleScene(ScheduleView.Month)) { openMonth() }

    @Test
    fun monthOpenLight() =
        shot("schedule-month-open-light", ScheduleScene(ScheduleView.Month), ThemeBase.Light) { openMonth() }

    @Test
    fun firstSync() {
        val syncing = SyncStatus(running = true)
        shot("schedule-first-sync", ScheduleScene(events = FakeEventRepository(emptyList()), status = syncing))
    }

    @Test
    fun noAccount() {
        val removed = SyncStatus(connected = false)
        shot("schedule-no-account", ScheduleScene(events = FakeEventRepository(emptyList()), status = removed))
    }

    @Test
    fun offline() {
        val offline = SyncStatus(loaded = true, problem = SyncProblem.Offline)
        shot("schedule-offline", ScheduleScene(status = offline))
    }

    @Test
    fun largeText() = shot("schedule-agenda-large-text", ScheduleScene(), fontScale = 2f)

    @Test
    fun largeTextThreeDays() =
        shot("schedule-three-days-large-text", ScheduleScene(ScheduleView.ThreeDays), fontScale = 2f)

    @Test
    fun light() = shot("schedule-agenda-light", ScheduleScene(), ThemeBase.Light)

    @Test
    fun dayLight() = shot("schedule-day-light", ScheduleScene(ScheduleView.Day), ThemeBase.Light)

    @Test
    fun threeDaysLight() = shot("schedule-three-days-light", ScheduleScene(ScheduleView.ThreeDays), ThemeBase.Light)

    @Test
    fun monthLight() = shot("schedule-month-light", ScheduleScene(ScheduleView.Month), ThemeBase.Light)

    @Test
    @Config(qualifiers = "w872dp-h340dp-land-420dpi")
    fun monthInAShortWindow() = shot("schedule-month-landscape", ScheduleScene(ScheduleView.Month))

    @Test
    fun black() = shot("schedule-month-black", ScheduleScene(ScheduleView.Month), ThemeBase.Black)

    @Test
    fun rightToLeft() = shot("schedule-agenda-rtl", ScheduleScene(), direction = LayoutDirection.Rtl)

    private fun declined(view: ScheduleView) = ScheduleScene(view, FakeEventRepository(SampleEvents.reviewDeclined))

    private fun hold() {
        compose.onNodeWithText("Exhibition walkthrough").performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun tapPill() {
        compose.onNodeWithText("October 2026").performClick()
        compose.waitForIdle()
    }

    private fun openMonth() {
        compose.dragDown(by = 0.4f)
    }

    private fun shot(
        name: String,
        scene: ScheduleScene,
        theme: ThemeBase = ThemeBase.Otus,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        arrange: ScheduleScene.() -> Unit = {},
    ) {
        with(scene) { compose.show(theme, fontScale, direction) }
        scene.arrange()
        compose.screenshot(name)
    }
}
