package com.otusfoss.calendar.app.pages

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarDeviceStores
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.core.cache.SealedCalendarCache
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.twoLogins
import com.otusfoss.calendar.waitFor
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.MarkingTextCipher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What was typed into a form when the device ends the app's process and the user comes back to it. */
@RunWith(RobolectricTestRunner::class)
class RestartedFormTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val server = EventServer()
    private val logins = twoLogins()
    private val rows = InMemoryCalendarCache()
    private val saved = mutableMapOf<String, InMemoryStringMapStore>()
    private val stores =
        CalendarDeviceStores(
            sealed = { name, _ -> saved.getOrPut(name) { InMemoryStringMapStore() } },
            cache = SealedCalendarCache(rows, MarkingTextCipher()),
        )
    private var services by mutableStateOf(process())
    private val restoration by lazy { StateRestorationTester(compose) }

    private fun process() = CalendarServices(logins, stores = stores) { JmapClient(server.engine) }

    @Before
    fun start() {
        val firstRun = firstRunDone()
        // The activity starts with the app's own content, which the tester takes the place of.
        compose.runOnUiThread { compose.activity.findViewById<ViewGroup>(android.R.id.content).removeAllViews() }
        restoration.setContent { App(services = services, firstRun = firstRun) }
        sync()
    }

    private fun restart() {
        services = process()
        restoration.emulateSavedInstanceStateRestore()
    }

    private fun sync() {
        val sync = services.reminderSources.sync
        var done = false
        compose.runOnUiThread {
            services.work.launch {
                sync.refresh()
                done = true
            }
        }
        compose.waitFor { done }
    }

    private fun press(label: String) {
        val described = hasContentDescription(label, substring = true) and hasClickAction()
        compose.waitForNode(described)
        compose.onNode(described).performClick()
    }

    private fun newEventCalled(title: String) {
        press("New event")
        compose.waitForNode(hasSetTextAction())
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(title)
    }

    private fun showOnly(account: String) {
        press("Open navigation")
        press("Switch account")
        compose.waitForNode(hasText(account) and isSelectable())
        compose.onNode(hasText(account) and isSelectable()).performClick()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.pressBack()
    }

    @Test
    fun anEventStaysInItsAccountWhoseKeptCopyCouldNotBeRead() {
        showOnly("Home")
        newEventCalled("Doctor")
        server.offline = true
        runBlocking { rows.write("home") { putValue("accounts", "no longer opens") } }

        restart()
        compose.waitForNode(hasText("Doctor"))
        sync()
        server.offline = false
        sync()
        press("Save,")

        compose.waitFor { server.newEvents.isNotEmpty() }
        assertEquals(listOf("cal.home.test" to "Doctor"), server.newEvents)
    }

    @Test
    fun aRefusedEventIsOfferedAgainAfterTheProcessEnded() {
        server.refuses = true
        newEventCalled("Framing")
        press("Save,")
        compose.waitForNode(hasText("Couldn't save the event"))

        restart()

        compose.waitForNode(hasText("Couldn't save the event"))
        compose.onNode(hasText("Edit") and hasClickAction()).performClick()
        compose.waitForNode(hasText("Framing"))
        server.refuses = false
        press("Save,")
        compose.waitFor { server.newEvents.isNotEmpty() }
        restart()
        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithText("Couldn't save the event").assertDoesNotExist()
    }
}
