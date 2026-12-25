package com.otusfoss.calendar.feature.settings

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.calendars.CalendarVariants
import com.otusfoss.calendar.feature.calendars.LargeText
import com.otusfoss.calendar.feature.settings.presentation.screens.CalendarSettingsScreen
import com.otusfoss.calendar.feature.settings.presentation.screens.SettingsActions
import com.otusfoss.calendar.feature.settings.presentation.screens.SettingsContent
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var picked: CalendarKey? = null
    private var reminder: List<Duration>? = null
    private var showsDeclined: Boolean? = null

    private val logins =
        listOf("studio", "home").map { ConnectedAccount(it, it, "alex@$it.test", "https://cal.$it.test") }
    private val content = SettingsContent(logins, SampleCalendars.accounts, CalendarSettings())

    @Test
    fun settingsShowWhatIsChosen() {
        show(content)

        compose.screenshot("settings")
    }

    @Test
    fun theDefaultCalendarIsPickedFromASheet() {
        show(content)

        compose.onNodeWithText("Default calendar").performClick()
        compose.screenshot("default-calendar")
        compose.onNodeWithText("Gallery").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()

        assertEquals(SampleCalendars.gallery.key, picked)
    }

    @Test
    fun theReminderIsPickedFromASheet() {
        show(content)

        compose.onNodeWithText("Reminder").performClick()
        compose.screenshot("settings_reminder")
        compose.onNodeWithText("1 hour before").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()

        assertEquals(listOf(1.hours), reminder)
    }

    @Test
    fun declinedEventsAreTurnedOff() {
        show(content)

        compose.onNodeWithText("Show declined events").assertIsOn().performClick()

        assertEquals(false, showsDeclined)
    }

    @Test
    fun remindersThatCannotShowAreNamedOnTheirRow() {
        show(content.copy(notificationsOff = true))

        compose.onNodeWithText("Notifications are off").assertExists()
        compose.screenshot("settings-notifications-off")
    }

    @Test
    fun withoutACalendarThereIsNoDefaultToPick() {
        show(content.copy(accounts = emptyList()))

        compose.onNodeWithText("Default calendar").assertHasNoClickAction()
        compose.screenshot("settings-no-calendars")
    }

    @Test
    fun aLongCalendarNameFadesInItsValue() {
        show(content.copy(accounts = CalendarVariants.longNames))

        compose.screenshot("settings-long-names")
    }

    @Test
    fun largeTextStillFits() {
        show(content, large = true)

        compose.screenshot("settings-large-text")
    }

    @Test
    fun settingsReadInTheLightTheme() {
        show(content, ThemeBase.Light)

        compose.screenshot("settings-light")
    }

    @Test
    fun settingsReadInTheBlackTheme() {
        show(content, ThemeBase.Black)

        compose.screenshot("settings-black")
    }

    private fun show(
        content: SettingsContent,
        theme: ThemeBase = ThemeBase.Otus,
        large: Boolean = false,
    ) {
        val actions =
            SettingsActions(
                onBack = {},
                onAccounts = {},
                onCalendars = {},
                onShowDeclined = { showsDeclined = it },
                onDefaultCalendar = { picked = it },
                onReminder = { reminder = it },
                onAppearance = {},
                onChangelog = {},
                onContributors = {},
                onLicense = {},
            )
        compose.showInTheme(theme) {
            if (large) {
                LargeText { CalendarSettingsScreen(content, actions) }
            } else {
                CalendarSettingsScreen(content, actions)
            }
        }
    }
}
