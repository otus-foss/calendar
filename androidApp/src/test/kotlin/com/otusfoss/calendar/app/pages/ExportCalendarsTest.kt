package com.otusfoss.calendar.app.pages

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.PASSWORD
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.openFromSidebar
import com.otusfoss.calendar.show
import com.otusfoss.calendar.waitFor
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An export from the Calendars page to the file the user saves. */
@RunWith(RobolectricTestRunner::class)
class ExportCalendarsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val server =
        EventServer().apply {
            add("lunch", "Lunch")
            add("review", "Poster review", repeats = true)
        }
    private val saved = mutableListOf<ExportedFile>()

    /** How the system's save dialog ends. */
    private val dialog = CompletableDeferred<Boolean?>()

    private val saver =
        CalendarFileSaver {
            saved += it
            dialog.await()
        }

    @Test
    fun theCalendarIsSavedWithItsEvents() {
        start()
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Calendars").performClick()
        compose.waitForNode(hasText("Export"))

        compose.onNodeWithText("Export").performClick()
        // The sheet's own action is drawn over the bar's word.
        compose.onAllNodes(hasText("Export") and hasClickAction()).onLast().performClick()

        compose.waitFor { saved.isNotEmpty() }
        // The toast's time would be up before the test looks at it.
        compose.mainClock.autoAdvance = false
        dialog.complete(true)
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Exported 2 events")).fetchSemanticsNodes().isNotEmpty()
        }

        val file = saved.single()
        val text = file.bytes.decodeToString()
        assertEquals("Work.ics", file.name)
        assertTrue(text, listOf("SUMMARY:Lunch", "SUMMARY:Poster review").all { it in text })
    }

    private fun start() {
        val url = "https://cal.studio.test/.well-known/jmap"
        val login = JmapLogin("studio", url, "alex@studio.test", "Studio")
        val logins = InMemoryLoginStore().apply { save(login, PASSWORD) }
        val services = CalendarServices(logins, fileSaver = saver) { JmapClient(server.engine) }
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        compose.runOnUiThread { services.work.launch { services.reminderSources.sync.refresh() } }
        compose.waitFor { services.reminderSources.sync.status.value.loaded }
    }
}
