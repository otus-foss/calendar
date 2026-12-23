package com.otusfoss.calendar.feature.invitations

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.showInTheme
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.sample.SamplePeople
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Everyone's times on a phone held sideways, where the hours get little height. The window is as high
 * as such a phone leaves between its system bars, which Robolectric does not draw.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w872dp-h340dp-land-420dpi")
class AvailabilityLandscapeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val work = TestScope(UnconfinedTestDispatcher())
    private val changes = ChangeToasts(ToastState(), work, MutableStateFlow(true))

    @After
    fun stop() = work.cancel()

    @Test
    fun theDayOpensWithTheMeetingAboveTheButton() {
        compose.showInTheme(content = invitePage(changes, walkthroughWith(listOf(SamplePeople.nina, SamplePeople.eli))))

        compose.onNodeWithContentDescription("See times").performClick()

        compose.screenshot("availability-landscape")
    }
}
