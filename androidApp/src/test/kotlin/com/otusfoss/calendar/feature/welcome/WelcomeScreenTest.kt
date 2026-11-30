package com.otusfoss.calendar.feature.welcome

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The welcome placeholder the app opens on, as MainActivity draws it. */
@RunWith(RobolectricTestRunner::class)
class WelcomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun welcome() {
        compose.onNodeWithText("Otus Calendar").assertExists()
        compose.screenshot("welcome")
    }
}
