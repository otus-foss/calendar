package com.otusfoss.calendar.app.pages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.PASSWORD
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.chevronBack
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.show
import com.otusfoss.calendar.waitFor
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The event pages in the app, over a server, moved between by the app's own navigation. */
@RunWith(RobolectricTestRunner::class)
class EventPagesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val server = EventServer()

    private val logins =
        InMemoryLoginStore().apply {
            val url = "https://cal.studio.test/.well-known/jmap"
            save(JmapLogin("studio", url, "alex@studio.test", "Studio"), PASSWORD)
        }

    private fun start(): CalendarServices {
        val services = CalendarServices(logins) { JmapClient(server.engine) }
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        sync(services)
        return services
    }

    private fun sync(services: CalendarServices) {
        compose.runOnUiThread { services.work.launch { services.reminderSources.sync.refresh() } }
    }

    private fun openEvent(
        services: CalendarServices,
        id: String,
        recurrenceId: String? = null,
    ) {
        val key = OccurrenceKey(EventKey(AccountKey("studio", "c1"), id), recurrenceId)
        compose.runOnUiThread { services.requests.openEvent(key) }
    }

    private fun tap(label: String) {
        compose.waitForNode(hasText(label) and hasClickAction())
        compose.onNode(hasText(label) and hasClickAction()).performClick()
    }

    private fun newEventCalled(title: String) {
        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithContentDescription("New event").performClick()
        compose.waitForNode(hasSetTextAction())
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(title)
    }

    @Test
    fun anEventDeletedElsewhereClosesItsPage() {
        server.add("walk", "Walkthrough")
        val services = start()
        openEvent(services, "walk")
        compose.waitForNode(hasText("Walkthrough"))

        server.delete("walk")
        sync(services)

        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithText("Walkthrough").assertDoesNotExist()
    }

    @Test
    fun aRefusedSaveOpensItsFormOverAnotherOneWhichStaysAsItWas() {
        server.refuses = true
        start()
        newEventCalled("Framing")
        compose.onNodeWithContentDescription("Save,", substring = true).performClick()
        compose.waitForNode(hasText("Couldn't save the event"))
        // Another new event, with the same start as the refused one.
        newEventCalled("Hanging")

        tap("Edit")

        compose.waitForNode(hasText("Framing"))
        compose.pressBack()
        tap("Discard")
        compose.waitForNode(hasText("Hanging"))
        compose.onNodeWithText("Hanging").assertIsDisplayed()
    }

    @Test
    fun ofTwoDatesThatAskAgainTheOpenedOneIsAnswered() {
        server.add("standup", "Standup", repeats = true, more = ACCEPTED_EXCEPT_TWO_DATES)
        val services = start()

        openEvent(services, "standup", recurrenceId = "2026-03-18T11:00:00")

        compose.waitForNode(hasText("Wednesday, 18 March 2026"))
        tap("Decline")
        compose.waitForNode(hasContentDescription("New event"))
        // The answer is sent once its toast has gone.
        compose.waitFor { server.patches.isNotEmpty() }
        val answer = "recurrenceOverrides/2026-03-18T11:00:00/participants~1me~1participationStatus"
        assertEquals(mapOf(answer to JsonPrimitive("declined")), server.patches.single().toMap())
    }

    @Test
    fun aSplitSeriesKeepsItsPage() {
        server.add("standup", "Standup", repeats = true)
        val services = start()
        openEvent(services, "standup", recurrenceId = "2026-03-11T11:00:00")
        compose.waitForNode(hasText("Standup"))

        compose.waitForNode(hasContentDescription("Reminder, None"))
        compose.onNodeWithContentDescription("Reminder, None").performClick()
        compose.onNode(hasText("1 hour before") and isSelectable()).performClick()
        tap("Done")
        tap("This and future events")

        compose.waitForNode(hasContentDescription("Reminder, 1 hour before"))
        compose.onNodeWithContentDescription("Delete").assertIsDisplayed()
        compose.chevronBack()
        compose.waitForNode(hasContentDescription("New event"))
    }
}

/** Nina's series, which the user accepted before two of its dates moved. */
private const val ACCEPTED_EXCEPT_TWO_DATES = """, "participants": {
        "nina": {"calendarAddress": "mailto:nina@studio.test", "roles": {"owner": true}},
        "me": {"calendarAddress": "mailto:alex@studio.test", "participationStatus": "accepted"}
    }, "recurrenceOverrides": {
        "2026-03-11T11:00:00": {"participants/me/participationStatus": "needs-action"},
        "2026-03-18T11:00:00": {"participants/me/participationStatus": "needs-action"}
    }"""
