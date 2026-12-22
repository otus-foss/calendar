package com.otusfoss.calendar.feature.calendars

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.calendars.presentation.CalendarActions
import com.otusfoss.calendar.feature.calendars.presentation.screens.CalendarScreen
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var backs = 0
    private var recolored: FolderColor? = null
    private var renamed: Pair<CalendarKey, String>? = null

    @Test
    fun aCalendarShowsItsNameColorAndVisibility() {
        show(SampleCalendars.gallery)

        compose.screenshot("calendar")
    }

    @Test
    fun theNameIsChangedInASheet() {
        show(SampleCalendars.gallery)

        compose.onNodeWithText("Name").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Exhibitions")
        compose.screenshot("calendar-name")
    }

    @Test
    fun theColorSheetChecksTheColorAndKeepsItUntilAnotherIsPicked() {
        show(SampleCalendars.gallery)

        compose.onNodeWithText("Color").performClick()
        compose.screenshot("calendar-color")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(null, recolored)

        compose.onNodeWithText("Color").performClick()
        compose.onNodeWithText("Pink").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(FolderColor.Pink, recolored)
    }

    @Test
    fun aColorThatIsNoneOfTheEightReadsAsDefaultAndIsKept() {
        show(SampleCalendars.gallery.copy(color = "tomato"))

        compose.onNodeWithText("Default").assertExists()
        compose.onNodeWithText("Color").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()

        assertEquals(null, recolored)
    }

    @Test
    fun aReadOnlyCalendarCanOnlyBeShownOrHidden() {
        show(SampleCalendars.gallery.copy(access = CalendarAccess()))

        compose.onNodeWithText("Name").assertIsNotEnabled()
        compose.onNodeWithText("Color").assertIsNotEnabled()
        compose.screenshot("calendar-read-only")
    }

    @Test
    fun aCalendarTheServerHasYetToMakeCanBeRenamedAndRecolored() {
        show(SampleCalendars.gallery.copy(access = CalendarAccess(), pending = true))

        compose.onNodeWithText("Name").assertIsEnabled()
        compose.onNodeWithText("Color").assertIsEnabled()
    }

    @Test
    fun thePageFollowsACalendarTheServerHasNamed() {
        val device = SampleCalendars.gallery.key.copy(id = "device:1")
        val named = SampleCalendars.gallery.copy(formerKey = device)

        show(named, opened = device)
        compose.onNodeWithText("Name").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Exhibitions")
        compose.onNodeWithContentDescription("Rename").performClick()
        compose.waitForIdle()

        assertEquals(0, backs)
        assertEquals(named.key to "Exhibitions", renamed)
    }

    @Test
    fun aCalendarThatIsGoneClosesThePage() {
        compose.showInTheme { CalendarScreen(SampleCalendars.accounts.drop(1), SampleCalendars.gallery.key, actions) }

        assertEquals(1, backs)
    }

    @Test
    fun theCalendarsStillBeingReadKeepThePageOpen() {
        compose.showInTheme { CalendarScreen(null, SampleCalendars.gallery.key, actions) }

        assertEquals(0, backs)
    }

    private val actions =
        CalendarActions(
            onBack = { backs++ },
            onRename = { key, name -> renamed = key to name },
            onRecolor = { _, color -> recolored = color },
            onShownChange = { _, _ -> },
        )

    private fun show(
        calendar: UserCalendar,
        opened: CalendarKey = calendar.key,
    ) {
        val account = CalendarAccount(SampleCalendars.studio, "Studio", calendars = listOf(calendar))
        compose.showInTheme { CalendarScreen(listOf(account), opened, actions) }
    }
}
