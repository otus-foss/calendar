package com.otusfoss.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.app.App
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.LoginOffers
import io.ktor.client.engine.mock.MockEngine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The first run on a device where Mail is signed in. */
@RunWith(RobolectricTestRunner::class)
class MailSignInTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val logins = InMemoryLoginStore()

    @Test
    fun oneTapSignsInWithACopyOfMailsLogin() {
        openSignIn(MailLogins("alex@studio.test"))
        compose.onNodeWithText("Continue as alex@studio.test").performClick()
        compose.waitForNode(hasText("Pick a look"))
        assertEquals(listOf("alex@studio.test"), logins.logins().map { it.username })
    }

    @Test
    fun severalAccountsAreAllPickedAndConnectTogether() {
        openSignIn(MailLogins("alex@studio.test", "nina@studio.test"))
        compose.onNodeWithText("alex@studio.test").assertIsOn()
        compose.onNodeWithText("nina@studio.test").assertIsOn()
        compose.onNodeWithText("Connect 2 Mail accounts").performClick()
        compose.waitForNode(hasText("Pick a look"))
        assertEquals(listOf("alex@studio.test", "nina@studio.test"), logins.logins().map { it.username })
    }

    @Test
    fun onlyThePickedAccountsConnect() {
        openSignIn(MailLogins("alex@studio.test", "nina@studio.test"))
        compose.onNodeWithText("alex@studio.test").performClick()
        compose.onNodeWithText("Connect 1 Mail account").assertIsEnabled()
        compose.onNodeWithText("nina@studio.test").performClick()
        compose.onNodeWithText("Select an account").assertIsNotEnabled()
        compose.onNodeWithText("nina@studio.test").performClick()
        compose.onNodeWithText("Connect 1 Mail account").performClick()
        compose.waitForNode(hasText("Pick a look"))
        assertEquals(listOf("nina@studio.test"), logins.logins().map { it.username })
    }

    @Test
    fun anAccountGoesByItsName() {
        openSignIn(MailLogins("alex@studio.test", name = "Alex Moreau"))
        compose.onNodeWithText("Continue as Alex Moreau").assertIsDisplayed()
    }

    @Test
    fun accountsWithTheSameNameGoByTheirUsernames() {
        openSignIn(MailLogins("alex@studio.test", "alex@home.test", name = "Alex Moreau"))
        compose.onNodeWithText("alex@studio.test").assertIsDisplayed()
        compose.onNodeWithText("alex@home.test").assertIsDisplayed()
    }

    @Test
    fun anAccountThatIsConnectedIsNotOfferedAgain() {
        openSignIn(MailLogins("alex@studio.test"))
        compose.onNodeWithText("Continue as alex@studio.test").performClick()
        compose.waitForNode(hasText("Pick a look"))
        compose.chevronBack()
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
        compose.onNodeWithText("Continue as alex@studio.test").assertDoesNotExist()
    }

    @Test
    fun aPasswordTheServerRefusesLeavesTheRestFilledIn() {
        openSignIn(MailLogins("alex@studio.test", password = "revoked"))
        compose.onNodeWithText("Continue as alex@studio.test").performClick()
        compose.waitForText("rejected this username or password")
        compose.onNodeWithContentDescription("Server").assertTextContains("cal.studio.test")
        compose.onNodeWithContentDescription("Username").assertTextContains("alex@studio.test")
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun aMailAccountWithoutCalendarsSaysSoAndIsNotSaved() {
        openSignIn(MailLogins("alex@studio.test"), fakeCalendarServer(offersCalendars = false))
        compose.onNodeWithText("Continue as alex@studio.test").performClick()
        compose.waitForText("doesn't offer calendars over JMAP")
        assertEquals(0, logins.logins().size)
    }

    @Test
    fun withoutMailThereIsOnlyTheForm() {
        openSignIn(MailLogins())
        compose.onNodeWithText("Continue as", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Server").assertIsDisplayed()
    }

    private fun openSignIn(
        mail: LoginOffers,
        server: MockEngine = fakeCalendarServer(),
    ) {
        val services = calendarServices(logins, server, mail)
        val firstRun = firstRunAhead()
        compose.show { App(services = services, firstRun = firstRun) }
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForIdle()
    }
}
