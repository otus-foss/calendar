package com.otusfoss.calendar.app.pages

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.PASSWORD
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.openFromSidebar
import com.otusfoss.calendar.show
import com.otusfoss.calendar.waitFor
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app with an account that holds no calendar yet. */
@RunWith(RobolectricTestRunner::class)
class NoCalendarYetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val server = EventServer(withCalendar = false)

    private val file = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:a\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"

    private fun start(): CalendarServices {
        val url = "https://cal.studio.test/.well-known/jmap"
        val logins =
            InMemoryLoginStore().apply {
                save(
                    JmapLogin("studio", url, "alex@studio.test", "Studio"),
                    PASSWORD,
                )
            }
        val services = CalendarServices(logins) { JmapClient(server.engine) }
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        sync(services)
        compose.waitFor {
            services.reminderSources.sync.status.value
                .run { loaded || problem != null }
        }
        return services
    }

    private fun sync(services: CalendarServices) {
        compose.runOnUiThread { services.work.launch { services.reminderSources.sync.refresh() } }
    }

    private fun open(services: CalendarServices) {
        compose.runOnUiThread {
            services.imports.open { listOf(PickedFile("Family.ics", file.encodeToByteArray())) }
        }
    }

    private fun stepUntil(matcher: SemanticsMatcher) =
        compose.waitFor {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun aFileOpenedOfflineWaitsForTheCalendars() {
        server.offline = true
        val services = start()

        // Stepped by hand: a timed toast keeps Compose busy until it is gone, and time that ran ahead
        // would end the wait for the account list before the list had its turn.
        compose.mainClock.autoAdvance = false
        open(services)
        stepUntil(hasText("Couldn't load calendars"))

        server.offline = false
        sync(services)
        stepUntil(hasText("Import calendars"))
    }

    @Test
    fun aFileIsOfferedANewCalendar() {
        val services = start()

        open(services)

        compose.waitForNode(hasText("Import calendars"))
        compose.onNodeWithText("New calendar").assertExists()
    }

    @Test
    fun thePagesShowNoSectionForTheAccount() {
        start()

        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Calendars").performClick()

        compose.waitForNode(hasText("No calendars yet"))
        compose.onNodeWithText("Studio").assertDoesNotExist()
    }
}
