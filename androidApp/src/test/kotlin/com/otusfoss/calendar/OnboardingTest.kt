package com.otusfoss.calendar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.calendar.app.LocalAllowNotifications
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val SAVE_ROUNDS = 20
private const val ROUND_MILLIS = 25L

/** The first run, from a device without accounts to the Schedule. */
@RunWith(RobolectricTestRunner::class)
class OnboardingTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aNewInstallOpensOnTheFirstRunAndCannotSkipTheSignIn() {
        compose.waitForNode(hasText("Otus Calendar"))
        compose.onNodeWithContentDescription("Step 1 of 5").assertIsDisplayed()
        compose.onNodeWithText("Connect an account").performClick()
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertDoesNotExist()
        compose.chevronBack()
        compose.onNodeWithContentDescription("Step 1 of 5").assertIsDisplayed()
    }

    @Test
    fun goingBackToTheWelcomeStepDropsASignInThatStillRuns() {
        val answer = CompletableDeferred<Unit>()
        val logins = InMemoryLoginStore()
        val services = calendarServices(logins, fakeCalendarServer { answer.await() })
        compose.show { App(services = services, firstRun = firstRunAhead()) }
        signIn()
        compose.chevronBack()
        compose.waitForNode(hasText("Otus Calendar"))

        answer.complete(Unit)
        // Nothing is left to wait for, so give a sign-in that was not dropped the time to save.
        // A save takes several turns of the main thread and a background one.
        repeat(SAVE_ROUNDS) {
            Thread.sleep(ROUND_MILLIS)
            compose.waitForIdle()
        }

        assertEquals(emptyList<JmapLogin>(), logins.logins())
    }

    @Test
    fun theWelcomeStepSaysWhichServersWork() {
        compose.waitForNode(hasText("Which providers work?"))
        compose.onNodeWithText("Which providers work?").performClick()
        compose.onNodeWithText("Stalwart").assertIsDisplayed()
        compose.onNodeWithText("Any other JMAP server with calendars").assertIsDisplayed()
    }

    @Test
    fun finishingOpensTheScheduleAndTheFirstRunDoesNotReturn() {
        val firstRun = firstRunAhead()
        var asked = 0
        start(firstRun) { asked++ }
        signIn()
        compose.waitForNode(hasText("Get reminded before events"))
        compose.onNodeWithText("Allow notifications").performClick()
        assertEquals(1, asked)
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Open calendar").performClick()
        compose.onNodeWithContentDescription("New event").assertIsDisplayed()
        assertTrue(firstRun.isFinished)
    }

    @Test
    fun notNowMovesOnWithoutAsking() {
        var asked = 0
        start(firstRunAhead()) { asked++ }
        signIn()
        compose.waitForNode(hasText("Not now"))
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("Pick a look").assertIsDisplayed()
        assertEquals(0, asked)
    }

    @Test
    fun whereThereIsNothingToAllowTheNotificationStepIsLeftOut() {
        start(firstRunAhead())
        signIn()
        compose.waitForNode(hasText("Pick a look"))
        compose.onNodeWithContentDescription("Step 3 of 4").assertIsDisplayed()
        compose.chevronBack()
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
        // A finished sign-in must not send the user straight on again.
        compose.onNodeWithText("Continue").assertIsDisplayed()
    }

    @Test
    fun theSummaryReopensAStepAndTheSignInDoesNotRunAhead() {
        start(firstRunAhead())
        signIn()
        compose.waitForNode(hasText("Pick a look"))
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Account").performClick()
        compose.onNodeWithText("Connect your account").assertIsDisplayed()
    }

    @Test
    fun addingAnotherAccountEndsTheFirstRunOnTheAccountsPage() {
        val firstRun = firstRunAhead()
        start(firstRun)
        signIn()
        compose.waitForNode(hasText("Pick a look"))
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Add another account").performClick()
        compose.waitForNode(hasText("Connected accounts"))
        assertTrue(firstRun.isFinished)
    }

    @Test
    fun aDeviceThatAlreadyHasAnAccountSkipsTheFirstRun() {
        val firstRun = firstRunAhead()
        assertFalse(firstRun.isFinished)
        start(firstRun, twoLogins())
        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithText("Otus Calendar").assertDoesNotExist()
        assertTrue(firstRun.isFinished)
    }

    @Test
    fun aSlowServerDoesNotHoldUpAnAccountThatIsSaved() {
        val firstRun = firstRunAhead()
        val services = calendarServices(twoLogins(), MockEngine { awaitCancellation() })
        compose.show { App(services = services, firstRun = firstRun) }
        compose.waitForNode(hasContentDescription("New event"))
        assertTrue(firstRun.isFinished)
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Accounts").assertIsDisplayed()
        compose.onNodeWithText("Connect a JMAP server").assertDoesNotExist()
    }

    @Test
    fun accountsThatCannotBeReadOpenThePagesAndAreAskedForAgainNextTime() {
        val firstRun = firstRunAhead()
        start(firstRun, UnreadableLogins)
        compose.waitForNode(hasContentDescription("New event"))
        compose.onNodeWithText("Otus Calendar").assertDoesNotExist()
        assertFalse(firstRun.isFinished)
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Accounts").performClick()
        compose.waitForText("Couldn't load saved accounts")
    }

    /** Starts the app, asking through [allow] for the permission to remind. */
    private fun start(
        firstRun: FirstRun,
        logins: LoginStore = InMemoryLoginStore(),
        allow: (() -> Unit)? = null,
    ) {
        val services = calendarServices(logins)
        compose.show {
            CompositionLocalProvider(LocalAllowNotifications provides allow) {
                App(services = services, firstRun = firstRun)
            }
        }
    }

    private object UnreadableLogins : LoginStore by InMemoryLoginStore() {
        override fun logins(): List<JmapLogin> = throw LoginStoreException("locked")
    }

    private fun signIn() {
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        compose.onNodeWithContentDescription("Server").performTextInput("cal.studio.test")
        compose.onNodeWithContentDescription("Username").performTextInput("alex@studio.test")
        compose.onNodeWithContentDescription("Password").performTextInput(PASSWORD)
        compose.onNodeWithText("Connect").performClick()
    }
}
