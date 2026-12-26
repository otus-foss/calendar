package com.otusfoss.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.FirstRun
import com.otusfoss.calendar.app.LocalAllowNotifications
import com.otusfoss.calendar.app.SharedSettings
import com.otusfoss.core.avatar.AvatarColor
import com.otusfoss.core.avatar.AvatarMark
import com.otusfoss.core.avatar.AvatarStyle
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.LoginOffers
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import kotlinx.coroutines.awaitCancellation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** Wider than any date written after "Shown as", and short of the row's button. */
private val DATE_LINE_WIDTH = 200.dp

/** Black is drawn only for the pages with the phone preview, which the theme recolors most. */
private val PICTURED_IN_BLACK = setOf("first_run_look", "theme")

/** Pictures of the first run, signing in, and the appearance pages, dark and light. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class ShellScreenshotTest(
    private val theme: ThemeBase,
    private val suffix: String,
) {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Painted over in the picture: what would differ from one day to the next. */
    private var covered by mutableStateOf(Rect.Zero)

    @Test
    fun firstRun() {
        start(firstRunAhead())
        compose.waitForNode(hasText("Otus Calendar"))
        picture("first_run_welcome")
        compose.onNodeWithText("Connect an account").performClick()
        picture("first_run_connect")
        typeAccount(PASSWORD)
        compose.waitForNode(hasText("Get reminded before events"))
        picture("first_run_notifications")
        compose.onNodeWithText("Not now").performClick()
        picture("first_run_look")
        compose.onNodeWithText("Continue").performClick()
        picture("first_run_ready")
    }

    @Test
    fun firstRunWithMail() {
        start(firstRunAhead(), mailLogins = MailLogins("alex@studio.test", name = "Alex Moreau"))
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        picture("first_run_connect_mail")
    }

    @Test
    fun firstRunConnectingWithMail() {
        val mail = MailLogins("alex@studio.test", name = "Alex Moreau")
        val waiting =
            object : LoginOffers by mail {
                override suspend fun password(id: String): String = awaitCancellation()
            }
        start(firstRunAhead(), mailLogins = waiting)
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForNode(hasText("Continue as Alex Moreau"))
        compose.onNodeWithText("Continue as Alex Moreau").performClick()
        compose.waitForNode(hasText("Continue as Alex Moreau") and isNotEnabled())
        picture("first_run_connect_mail_connecting")
    }

    @Test
    fun firstRunWithTheAccountsPictures() {
        val icon = AvatarStyle(AvatarColor.Green.id, AvatarMark.Icon("home"))
        val pictures = listOf(sharedPicture(photo = demoPhoto()), sharedPicture(style = icon))
        start(firstRunAhead(), mailLogins = MailLogins("alex@studio.test", "alex@home.test", pictures = pictures))
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        compose.waitForNode(hasText("alex@studio.test"))
        // The initial stands in for the photo until it is decoded.
        compose.waitFor { compose.onAllNodesWithText("A", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        picture("first_run_connect_mail_pictures")
    }

    @Test
    fun firstRunWithTwoMailAccounts() {
        start(firstRunAhead(), mailLogins = MailLogins("alex@studio.test", "alex@home.test"))
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        picture("first_run_connect_mail_two")
        compose.onNodeWithText("alex@studio.test").performClick()
        compose.onNodeWithText("alex@home.test").performClick()
        picture("first_run_connect_mail_none_picked")
    }

    @Test
    @Config(qualifiers = "w872dp-h340dp-land-420dpi")
    fun firstRunWithTwoMailAccountsInLandscape() {
        start(firstRunAhead(), mailLogins = MailLogins("alex@studio.test", "alex@home.test"))
        compose.waitForNode(hasText("Connect an account"))
        compose.onNodeWithText("Connect an account").performClick()
        picture("first_run_connect_mail_landscape")
    }

    @Test
    fun accounts() {
        start(firstRunDone(), twoLogins())
        openSettingsPage("Accounts")
        compose.waitForNode(hasText("Home"))
        compose.waitForNode(hasText("Studio"))
        picture("accounts")
    }

    @Test
    fun noAccountsAndARefusedSignIn() {
        start(firstRunDone())
        openSettingsPage("Accounts")
        picture("accounts_empty")
        compose.onNodeWithText("Connect an account").performClick()
        typeAccount("wrong")
        compose.waitForText("rejected this username or password")
        picture("connect_account_error")
    }

    @Test
    fun appearanceAndTheme() {
        start(firstRunDone())
        openSettingsPage("Appearance")
        coverTodaysDate()
        picture("appearance")
        covered = Rect.Zero
        compose.onNodeWithText("Theme").performClick()
        compose.waitForNode(hasText("Colors"))
        picture("theme")
    }

    private fun start(
        firstRun: FirstRun,
        logins: LoginStore = InMemoryLoginStore(),
        mailLogins: LoginOffers? = null,
    ) {
        val services = calendarServices(logins, mailLogins = mailLogins)
        val state = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(base = theme)) }
        val settings = SharedSettings(theme = state)
        compose.show {
            Box(Modifier.drawWithContent { drawCovered() }) {
                CompositionLocalProvider(LocalAllowNotifications provides {}) {
                    App(settings, services, firstRun)
                }
            }
        }
    }

    private fun ContentDrawScope.drawCovered() {
        drawContent()
        drawRect(OtusColors.text3, covered.topLeft, covered.size)
    }

    /** The date format row shows today's date as its example. */
    private fun coverTodaysDate() {
        val line =
            compose
                .onNodeWithText("Shown as", substring = true, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        covered = line.copy(right = line.left + with(compose.density) { DATE_LINE_WIDTH.toPx() })
    }

    private fun openSettingsPage(row: String) {
        compose.openFromSidebar("Settings")
        compose.onNodeWithText(row).performClick()
    }

    private fun typeAccount(password: String) {
        compose.onNodeWithContentDescription("Server").performTextInput("cal.studio.test")
        compose.onNodeWithContentDescription("Username").performTextInput("alex@studio.test")
        compose.onNodeWithContentDescription("Password").performTextInput(password)
        compose.onNodeWithText("Connect").performClick()
    }

    private fun picture(name: String) {
        if (theme != ThemeBase.Black || name in PICTURED_IN_BLACK) compose.screenshot("${name}_$suffix")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{1}")
        fun themes() =
            listOf(
                arrayOf<Any>(ThemeBase.Otus, "dark"),
                arrayOf<Any>(ThemeBase.Light, "light"),
                arrayOf<Any>(ThemeBase.Black, "black"),
            )
    }
}
