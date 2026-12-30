package com.otusfoss.calendar.app.pages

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
        compose.runOnUiThread { services.work.launch { services.reminderSources.sync.refresh() } }
        compose.waitFor { services.reminderSources.sync.status.value.loaded }
        return services
    }

    @Test
    fun aFileIsOfferedANewCalendar() {
        val file = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:a\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        val services = start()

        compose.runOnUiThread {
            services.imports.open { listOf(PickedFile("Family.ics", file.encodeToByteArray())) }
        }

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
