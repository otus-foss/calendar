package com.otusfoss.calendar

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Moving between pages in the app as the device starts it. */
@RunWith(RobolectricTestRunner::class)
class NavigationTest {
    /** Runs before the activity starts, so the app opens past the first run. */
    @get:Rule(order = 0)
    val firstRunDone =
        object : ExternalResource() {
            override fun before() {
                ApplicationProvider.getApplicationContext<Context>().firstRunChoice().write("true")
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun everySettingsPageLeadsBackToTheOneItOpenedFrom() {
        compose.openFromSidebar("Settings")
        open("Accounts", expect = "Connected accounts")
        compose.chevronBack()
        open("Appearance", expect = "Date format")
        open("Theme", expect = "Colors")
        compose.pressBack()
        compose.onNodeWithText("Date format").assertIsDisplayed()
        compose.pressBack()
        compose.onNodeWithText("Calendars").performClick()
        compose.onNodeWithText("Accounts").assertDoesNotExist()
        compose.pressBack()
        compose.onNodeWithText("Accounts").assertIsDisplayed()
    }

    @Test
    fun theChevronOfSettingsLeadsToTheSchedule() {
        compose.openFromSidebar("Settings")
        compose.chevronBack()
        compose.onNodeWithContentDescription("New event").assertIsDisplayed()
    }

    @Test
    fun systemBackFromASidebarPageReturnsToTheSchedule() {
        listOf("Invitations", "Settings").forEach { entry ->
            compose.openFromSidebar(entry)
            compose.onNodeWithContentDescription("Open navigation").assertDoesNotExist()
            compose.pressBack()
            compose.onNodeWithContentDescription("New event").assertIsDisplayed()
        }
    }

    @Test
    fun aSwipeOpensTheSidebarOnASidebarPageWhichItMarks() {
        compose.openFromSidebar("Invitations")
        openSidebarOver("Invitations")
        compose.onNode(hasText("Invitations") and isSelectable()).assertIsSelected()
    }

    @Test
    fun backClosesTheSidebarBeforeItLeavesThePageUnderIt() {
        listOf("Invitations", "Settings").forEach { page ->
            compose.openFromSidebar(page)
            openSidebarOver(page)
            compose.pressBack()
            compose.waitUntil { compose.onAllNodes(sidebarSettings).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText(page).assertIsDisplayed()
            compose.pressBack()
            compose.onNodeWithContentDescription("New event").assertIsDisplayed()
        }
    }

    @Test
    fun aReminderOpensItsEventOverTheSchedule() {
        openReminder()
        compose.onNodeWithText("Event").assertIsDisplayed()
        compose.chevronBack()
        compose.onNodeWithContentDescription("New event").assertIsDisplayed()
    }

    @Test
    fun backFromTheEventOfAReminderReturnsToThePageItCameOver() {
        compose.openFromSidebar("Settings")
        open("Accounts", expect = "Connected accounts")
        openReminder()
        compose.chevronBack()
        compose.onNodeWithText("Connected accounts").assertIsDisplayed()
    }

    @Test
    fun aReminderClosesTheSidebar() {
        compose.waitForNode(hasContentDescription("Open navigation"))
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.waitForNode(hasContentDescription("Settings"))
        openReminder()
        compose.waitUntil { compose.onAllNodes(hasContentDescription("Settings")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Event").assertIsDisplayed()
    }

    @Test
    fun theOpenPageSurvivesTheActivityBeingRecreated() {
        compose.openFromSidebar("Settings")
        open("Accounts", expect = "Connected accounts")
        compose.activityRule.scenario.recreate()
        compose.waitForNode(hasText("Connected accounts"))
        compose.pressBack()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
    }

    private val sidebarSettings = hasContentDescription("Settings")

    /** Swipes the sidebar open over [page], from its top panel, so at the title's height. */
    private fun openSidebarOver(page: String) {
        val title =
            compose
                .onNodeWithText(page)
                .fetchSemanticsNode()
                .boundsInRoot.center.y
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.2f, title), Offset(width * 0.8f, title)) }
        compose.waitForNode(sidebarSettings)
    }

    /** Opens an event as its tapped reminder does. */
    private fun openReminder() {
        val key = OccurrenceKey(EventKey(AccountKey("alex@studio.test", "studio"), "review"))
        compose.runOnUiThread {
            (compose.activity.application as OtusCalendarApplication).services.requests.openEvent(key)
        }
        compose.waitForNode(hasText("Event"))
    }

    /** Opens the page of [row], which shows [expect]. */
    private fun open(
        row: String,
        expect: String,
    ) {
        compose.onNodeWithText(row).performClick()
        compose.waitForNode(hasText(expect))
    }
}
