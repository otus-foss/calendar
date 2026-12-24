package com.otusfoss.calendar.feature.calendars

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsActions
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsContent
import com.otusfoss.calendar.feature.calendars.presentation.screens.CalendarsScreen
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var opened: CalendarKey? = null
    private var shownChange: Pair<CalendarKey, Boolean>? = null
    private var created: Pair<AccountKey, String>? = null
    private var imports = 0

    private val listed = CalendarsContent.Listed(SampleCalendars.accounts)

    @Test
    fun everyAccountsCalendarsHaveTheirSwitch() {
        show(listed)

        compose.screenshot("calendars")
    }

    @Test
    fun aRowOpensItsCalendarAndItsSwitchOnlyHidesIt() {
        show(listed)

        compose.onNodeWithContentDescription("Show Gallery").performClick()
        assertEquals(SampleCalendars.gallery.key to false, shownChange)
        assertEquals(null, opened)

        compose.onNodeWithText("Work").performClick()
        assertEquals(SampleCalendars.work.key, opened)
    }

    @Test
    fun theHeadersButtonImportsWhereACalendarTakesEvents() {
        show(listed)
        compose.onNodeWithContentDescription("Import from a file").performClick()
        assertEquals(1, imports)

        val readOnly = SampleCalendars.gallery.copy(access = CalendarAccess())
        val shared = SampleCalendars.accounts.first().copy(calendars = listOf(readOnly), mayCreateCalendar = false)
        show(CalendarsContent.Listed(listOf(shared)))
        compose.onNodeWithContentDescription("Import from a file").assertDoesNotExist()
    }

    @Test
    fun aNewCalendarGoesIntoTheAccountOnShow() {
        show(listed, chosen = SampleCalendars.home)

        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Print shop")
        compose.screenshot("new-calendar")
        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()

        assertEquals(SampleCalendars.home to "Print shop", created)
    }

    @Test
    fun thePickedAccountStaysWhenASyncReordersTheAccounts() {
        var content by mutableStateOf(listed)
        compose.showInTheme { CalendarsScreen(content, actions, chosen = SampleCalendars.home) }
        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Print shop")

        compose.runOnUiThread { content = CalendarsContent.Listed(SampleCalendars.accounts.reversed()) }
        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()

        assertEquals(SampleCalendars.home to "Print shop", created)
    }

    @Test
    fun aNewCalendarWaitsForAnotherChoiceOnceItsAccountTakesNone() {
        var content by mutableStateOf(listed)
        compose.showInTheme { CalendarsScreen(content, actions, chosen = SampleCalendars.home) }
        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Print shop")
        compose.runOnIdle {
            val left = SampleCalendars.accounts.map { it.copy(mayCreateCalendar = it.key != SampleCalendars.home) }
            content = CalendarsContent.Listed(left)
        }

        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()
        assertEquals(null, created)

        compose.onNodeWithText("Account").performClick()
        compose.onNode(hasText("Studio") and isSelectable()).performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Create").performClick()
        compose.waitForIdle()
        assertEquals(SampleCalendars.studio to "Print shop", created)
    }

    @Test
    fun oneAccountNamesNoAccount() {
        show(CalendarsContent.Listed(SampleCalendars.accounts.take(1)))
        compose.onNodeWithText("Studio").assertDoesNotExist()
        compose.screenshot("calendars-one-account")

        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNodeWithText("Account").assertDoesNotExist()
    }

    @Test
    fun anAccountWithoutCalendarsHasNoSectionButTakesANewOne() {
        val (studio, home) = SampleCalendars.accounts
        show(CalendarsContent.Listed(listOf(studio, home.copy(calendars = emptyList()))), chosen = home.key)
        compose.onNodeWithText("Studio").assertDoesNotExist()
        compose.onNodeWithText("Home").assertDoesNotExist()

        compose.onNodeWithContentDescription("New calendar").performClick()
        compose.onNodeWithText("Home").assertExists()
    }

    @Test
    fun calendarsOnTheirWayReadAsLoading() {
        show(CalendarsContent.Loading)

        compose.screenshot("calendars-loading")
    }

    @Test
    fun noCalendarIsOfferedWhereTheServerTakesNone() {
        show(CalendarsContent.Listed(SampleCalendars.accounts.map { it.copy(mayCreateCalendar = false) }))

        compose.onNodeWithContentDescription("New calendar").assertDoesNotExist()
    }

    @Test
    fun noLoginOffersToConnectOne() {
        show(CalendarsContent.NoLogins)

        compose.onNodeWithContentDescription("New calendar").assertDoesNotExist()
        compose.screenshot("calendars-empty")
    }

    @Test
    fun calendarsThatCouldNotBeReadOfferAnotherTry() {
        show(CalendarsContent.Unreadable(SyncProblem.Offline))

        compose.screenshot("calendars-unreadable")
    }

    @Test
    fun anAccountThatCouldNotBeReadIsNamedOverTheOthers() {
        val studio = SampleCalendars.accounts.take(1)
        show(CalendarsContent.Listed(studio, listOf("alex@home.test"), SyncProblem.SignIn))

        compose.onNodeWithText("Open accounts").assertExists()
        compose.screenshot("calendars-unread-account")
    }

    @Test
    fun threeAccountsWithManyCalendarsScroll() {
        show(CalendarsContent.Listed(CalendarVariants.crowded))

        compose.screenshot("calendars-crowded")
    }

    @Test
    fun longNamesWrapBesideTheSwitch() {
        show(CalendarsContent.Listed(CalendarVariants.longNames))

        compose.screenshot("calendars-long-names")
    }

    @Test
    fun largeTextStillFits() {
        show(listed, large = true)

        compose.screenshot("calendars-large-text")
    }

    @Test
    fun theListReadsInTheLightTheme() {
        show(listed, ThemeBase.Light)

        compose.screenshot("calendars-light")
    }

    @Test
    fun theListReadsInTheBlackTheme() {
        show(listed, ThemeBase.Black)

        compose.screenshot("calendars-black")
    }

    private fun show(
        content: CalendarsContent,
        theme: ThemeBase = ThemeBase.Otus,
        chosen: AccountKey? = null,
        large: Boolean = false,
    ) {
        compose.showInTheme(theme) {
            if (large) {
                LargeText { CalendarsScreen(content, actions, chosen) }
            } else {
                CalendarsScreen(content, actions, chosen)
            }
        }
    }

    private val actions =
        CalendarsActions(
            onBack = {},
            onOpen = { opened = it },
            onShownChange = { calendar, shown -> shownChange = calendar to shown },
            onCreate = { account, name -> created = account to name },
            onRetry = {},
            onAccounts = {},
            onImport = { imports++ },
        )
}
