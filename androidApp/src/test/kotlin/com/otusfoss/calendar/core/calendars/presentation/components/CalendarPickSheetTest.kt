package com.otusfoss.calendar.core.calendars.presentation.components

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.showSheet
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarPickSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val picked = mutableListOf<CalendarKey>()
    private val holidays =
        UserCalendar(CalendarKey(SampleCalendars.home, "holidays"), "Holidays", access = CalendarAccess())

    private fun show() {
        val accounts =
            SampleCalendars.accounts.map { account ->
                if (account.key == SampleCalendars.home) {
                    account.copy(calendars = account.calendars + holidays)
                } else {
                    account
                }
            }
        compose.showSheet { close ->
            CalendarPickSheet("Default calendar", accounts, SampleCalendars.work.key, { picked += it }, close)
        }
    }

    private fun row(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun done() {
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
    }

    @Test
    fun onlyCalendarsThatTakeEventsAreOffered() {
        show()

        row("Work").assertIsSelected()
        row("Gallery").assertExists()
        row("Personal").assertExists()
        compose.onNodeWithText("Holidays").assertDoesNotExist()
    }

    @Test
    fun doneReturnsTheChosenCalendar() {
        show()
        row("Personal").performClick()
        done()

        assertEquals(listOf(SampleCalendars.personal.key), picked)
    }

    @Test
    fun choosingTheSameCalendarReturnsNothing() {
        show()
        row("Gallery").performClick()
        row("Work").performClick()
        done()

        assertEquals(emptyList<CalendarKey>(), picked)
    }

    @Test
    fun defaultCalendar() {
        show()
        compose.screenshot("sheet-calendar")
    }
}
