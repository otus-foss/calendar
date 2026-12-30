package com.otusfoss.calendar.app.pages

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.PASSWORD
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.openFromSidebar
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.show
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Long enough for the first sync of a cold test process on a busy machine. */
private const val FIRST_SYNC_MILLIS = 60_000L

/** What the Accounts page asks before an account goes, over a server. */
@RunWith(RobolectricTestRunner::class)
class AccountsPageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val server = EventServer()

    private val logins =
        InMemoryLoginStore().apply {
            val url = "https://cal.studio.test/.well-known/jmap"
            save(JmapLogin("studio", url, "alex@studio.test", "Studio"), PASSWORD)
        }

    /** Starts the app, lets it sync, and then takes the server out of reach. */
    private fun startThenLoseTheServer() {
        server.add("walk", "Walkthrough")
        val services = CalendarServices(logins) { JmapClient(server.engine) }
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        compose.runOnUiThread { services.work.launch { services.reminderSources.sync.refresh() } }
        // The event's page shows once the account has been read.
        val walk = OccurrenceKey(EventKey(AccountKey("studio", "c1"), "walk"), null)
        compose.runOnUiThread { services.requests.openEvent(walk) }
        compose.waitUntil(FIRST_SYNC_MILLIS) {
            compose.onAllNodes(hasText("Walkthrough")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.pressBack()
        server.offline = true
    }

    private fun save(title: String) {
        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithContentDescription("New event").performClick()
        compose.waitForNode(hasSetTextAction())
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(title)
        val save = hasContentDescription("Save,", substring = true)
        compose.waitForNode(save)
        compose.onNode(save).performClick()
    }

    private fun askToRemove() {
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Accounts").performClick()
        compose.onNodeWithContentDescription("Remove Studio").performClick()
        compose.waitForNode(hasText("Remove Studio?"))
    }

    @Test
    fun anEventSavedOfflineIsSaidToBeLost() {
        startThenLoseTheServer()
        save("Framing")

        askToRemove()

        compose.waitForNode(hasText("1 change that hasn't synced will be lost."))
    }

    @Test
    fun severalWaitingChangesAreCounted() {
        startThenLoseTheServer()
        listOf("Framing", "Hanging", "Lighting").forEach(::save)

        askToRemove()

        compose.waitForNode(hasText("3 changes that haven't synced will be lost."))
    }

    @Test
    fun withNothingWaitingTheQuestionSaysWhatStays() {
        startThenLoseTheServer()

        askToRemove()

        compose.waitForNode(hasText("Removes it from this app only. Your account and calendars stay on your server."))
    }
}
