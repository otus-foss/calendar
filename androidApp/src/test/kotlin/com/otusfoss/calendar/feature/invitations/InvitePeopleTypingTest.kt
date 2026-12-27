package com.otusfoss.calendar.feature.invitations

import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The "To" line of the invite page under the finger and under a hardware keyboard. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class InvitePeopleTypingTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))
    private val both = listOf(SamplePeople.nina, SamplePeople.eli)

    @After
    fun stop() = work.cancel()

    private fun show(invited: List<Person> = emptyList()) =
        compose.showInTheme(content = invitePage(changes, walkthroughWith(invited)))

    private fun field() = compose.onNode(hasSetTextAction())

    private fun chip(person: Person) = compose.onNodeWithContentDescription(person.email)

    private fun tapDescribed(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    private fun press(key: Key) {
        field().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    @Test
    fun withNobodyInvitedThePageOpensWithTheCursorInTo() {
        show()

        field().assertIsFocused()
    }

    @Test
    fun withGuestsAlreadyInvitedThePageOpensWithoutACursor() {
        show(both)

        field().assertIsNotFocused()
    }

    @Test
    fun afterARotationTheCursorIsNotPutBack() {
        val content = invitePage(changes)
        // The activity starts with the app's own content, which the tester takes the place of.
        compose.runOnUiThread { compose.activity.findViewById<ViewGroup>(android.R.id.content).removeAllViews() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent { OtusTheme(ThemeChoice(ThemeBase.Otus).palette) { content() } }
        field().assertIsFocused()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        field().assertIsNotFocused()
    }

    @Test
    fun onTheWayBackFromTheTimesTheCursorIsNotPutBack() {
        show()
        field().performTextInput("nina@studio.test,")
        compose.waitForIdle()

        tapDescribed("See times")
        tapDescribed("Back")

        field().assertIsNotFocused()
    }

    @Test
    fun aTappedChipGoesBackIntoTheFieldWithTheCursorAtItsEnd() {
        show(both)

        chip(SamplePeople.eli).performTouchInput { click() }
        compose.waitForIdle()

        val end = TextRange("Eli Baum <eli@studio.test>".length)
        field().assertIsFocused()
        field().assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, end))
    }

    @Test
    fun aChipTappedWhileTheFieldHasTheCursorStaysInTheField() {
        show()
        field().performTextInput("eli@studio.test,")
        compose.waitForIdle()

        chip(SamplePeople.eli).performTouchInput { click() }
        compose.waitForIdle()

        field().assertIsFocused().assertTextEquals("eli@studio.test")
        chip(SamplePeople.eli).assertDoesNotExist()
    }

    @Test
    fun aChipTappedWhileTheFieldHasTheCursorBringsTheKeyboardBack() {
        var raised = 0
        val keyboard =
            object : SoftwareKeyboardController {
                override fun show() {
                    raised++
                }

                override fun hide() = Unit
            }
        val page = invitePage(changes)
        compose.showInTheme { CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) { page() } }
        field().performTextInput("eli@studio.test,")
        compose.waitForIdle()

        chip(SamplePeople.eli).performTouchInput { click() }
        compose.waitForIdle()

        assertEquals(1, raised)
    }

    @Test
    fun enterOnAHardwareKeyboardMakesAChipOfATypedAddress() {
        show()
        field().performTextInput("eli@studio.test")
        chip(SamplePeople.eli).assertDoesNotExist()

        press(Key.Enter)

        chip(SamplePeople.eli).assertExists()
    }

    @Test
    fun backspaceOnAHardwareKeyboardInTheEmptyFieldRemovesTheLastChip() {
        show(both)
        field().requestFocus()

        press(Key.Backspace)

        chip(SamplePeople.eli).assertDoesNotExist()
        chip(SamplePeople.nina).assertExists()
    }

    @Test
    fun arrowKeysAndEnterOnAHardwareKeyboardInviteASuggestedPerson() {
        show()
        field().performTextInput("s")
        // Past the pause in typing after which people are searched.
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()

        press(Key.DirectionDown)
        press(Key.DirectionDown)
        press(Key.Enter)

        chip(SamplePeople.nina).assertExists()
        chip(SamplePeople.ruby).assertDoesNotExist()
    }
}
