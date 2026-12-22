package com.otusfoss.calendar

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.app.App
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import io.ktor.client.engine.mock.MockEngine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Signing in on the Accounts page, against a mock JMAP server. */
@RunWith(RobolectricTestRunner::class)
class AccountConnectionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val logins = InMemoryLoginStore()

    @Test
    fun aWrongPasswordSavesNothingAndSaysWhy() {
        openConnectSheet()
        connect(password = "wrong")
        compose.waitForText("rejected this username or password")
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun anAccountWithoutCalendarsSavesNothingAndSaysWhy() {
        openConnectSheet(fakeCalendarServer(offersCalendars = false))
        connect()
        compose.waitForText("doesn't offer calendars over JMAP")
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun aServerThatCannotBeReachedSavesNothingAndSaysWhy() {
        openConnectSheet()
        connect(server = UNKNOWN_HOST)
        compose.waitForText("Couldn't reach the server")
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun aConnectedAccountIsListedAndNamedInSettings() {
        openConnectSheet()
        connect()
        compose.waitForNode(hasText("Studio"))
        compose.onNodeWithContentDescription("Server").assertDoesNotExist()
        compose.chevronBack()
        compose.waitForText("alex@studio.test")
        assertEquals(1, logins.logins().size)
    }

    private fun openConnectSheet(server: MockEngine = fakeCalendarServer()) {
        val services = calendarServices(logins, server)
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Accounts").performClick()
        compose.onNodeWithText("Connect an account").performClick()
    }

    private fun connect(
        server: String = "cal.studio.test",
        password: String = PASSWORD,
    ) {
        compose.onNodeWithContentDescription("Server").performTextInput(server)
        compose.onNodeWithContentDescription("Username").performTextInput("alex@studio.test")
        compose.onNodeWithContentDescription("Password").performTextInput(password)
        compose.onNodeWithText("Connect").performClick()
    }
}
