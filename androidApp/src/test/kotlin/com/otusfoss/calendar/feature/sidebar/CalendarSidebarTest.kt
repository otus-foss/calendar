package com.otusfoss.calendar.feature.sidebar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.feature.calendars.CalendarVariants
import com.otusfoss.calendar.feature.calendars.LargeText
import com.otusfoss.calendar.feature.sidebar.domain.InstalledBuild
import com.otusfoss.calendar.feature.sidebar.domain.ReleaseChannel
import com.otusfoss.calendar.feature.sidebar.presentation.components.CalendarSidebar
import com.otusfoss.calendar.feature.sidebar.presentation.components.SidebarActions
import com.otusfoss.calendar.feature.sidebar.presentation.components.SidebarContent
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.shared.sidebar.components.SidebarState
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CalendarSidebarTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private var shownChange: Pair<CalendarKey, Boolean>? = null

    private val pending =
        listOf(Invitation(EventDetails(SampleEvents.opening), Person("nina@studio.test", "Nina Rossi")))

    @Test
    fun theSidebarListsEveryAccountsCalendars() {
        show(SampleCalendars.accounts)

        compose.screenshot("sidebar")
    }

    @Test
    fun aHiddenCalendarReadsAsOff() {
        val accounts = SampleCalendars.accounts
        val hidden = accounts.last().copy(calendars = listOf(SampleCalendars.personal.copy(shown = false)))
        show(accounts.dropLast(1) + hidden)

        compose.screenshot("sidebar-hidden")
    }

    @Test
    fun aTapShowsOrHidesACalendar() {
        show(SampleCalendars.accounts)

        compose.onNode(hasText("Gallery") and isOn).performClick()

        assertEquals(SampleCalendars.gallery.key to false, shownChange)
    }

    @Test
    fun theSwitcherListsEveryAccountWithItsCalendarCount() {
        show(SampleCalendars.accounts)

        compose.onNodeWithContentDescription("Switch account").performClick()

        compose.onNodeWithText("2 accounts · 3 calendars").assertExists()
        compose.onNodeWithText("2 calendars").assertExists()
        compose.onNodeWithText("1 calendar").assertExists()
        compose.screenshot("sidebar-accounts")
    }

    @Test
    fun oneAccountHasNoSwitcherAndNoCaption() {
        show(SampleCalendars.accounts.take(1))

        compose.onNodeWithContentDescription("Switch account").assertDoesNotExist()
        compose.onAllNodesWithText("Studio").assertCountEquals(0)
        compose.screenshot("sidebar-one-account")
    }

    @Test
    fun manyCalendarsScrollUnderTheHeader() {
        show(CalendarVariants.crowded)

        compose.screenshot("sidebar-crowded")
    }

    @Test
    fun longNamesFadeAtTheirEnd() {
        show(CalendarVariants.longNames, chosen = 0)

        compose.screenshot("sidebar-long-names")
    }

    @Test
    fun largeTextStillFits() {
        show(SampleCalendars.accounts, large = true)

        compose.screenshot("sidebar-large-text")
    }

    @Test
    fun theSidebarReadsInTheLightTheme() {
        show(SampleCalendars.accounts, theme = ThemeBase.Light)

        compose.screenshot("sidebar-light")
    }

    @Test
    fun theSidebarReadsInTheBlackTheme() {
        show(SampleCalendars.accounts, theme = ThemeBase.Black)

        compose.screenshot("sidebar-black")
    }

    private val isOn = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On)

    private fun show(
        accounts: List<CalendarAccount>,
        chosen: Int? = null,
        theme: ThemeBase = ThemeBase.Otus,
        large: Boolean = false,
    ) {
        val content =
            SidebarContent(
                accounts,
                chosen = chosen?.let { accounts[it].key },
                avatars = accounts.mapIndexed { index, it -> it.key to avatar(it.name, index) }.toMap(),
                pending = pending,
                build = InstalledBuild(ReleaseChannel.Nightly, "17.10.26"),
            )
        val actions = SidebarActions({}, { calendar, shown -> shownChange = calendar to shown }, {}, {})
        compose.showInTheme(theme) {
            val sidebar = @Composable {
                CalendarSidebar(remember { SidebarState(initiallyOpen = true) }, content, actions)
            }
            if (large) LargeText(sidebar) else sidebar()
        }
    }

    private fun avatar(
        name: String,
        index: Int,
    ) = ChipAvatar(name.take(2).uppercase(), index)
}
