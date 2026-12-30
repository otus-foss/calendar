package com.otusfoss.calendar

import android.content.Context
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Turning the device reaches the running app. */
@RunWith(RobolectricTestRunner::class)
class TurnTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun aTurnKeepsTheCursorInTheEventTitleAndTheSystemBarIcons() {
        ApplicationProvider.getApplicationContext<Context>().firstRunChoice().write("true")
        Robolectric.buildActivity(MainActivity::class.java).setup().use { calendar ->
            fun lightStatusBars(): Boolean {
                val window = calendar.get().window
                return compose.runOnIdle {
                    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
                }
            }
            compose.waitForNode(hasContentDescription("New event"))
            compose.onNode(hasContentDescription("New event")).performClick()
            compose.waitForNode(hasSetTextAction())
            val title = compose.onAllNodes(hasSetTextAction())[0]
            title.performTextInput("Din")
            val icons = lightStatusBars()

            RuntimeEnvironment.setQualifiers("+land")
            calendar.configurationChange()
            // What Android's window does for a change the activity handles itself.
            compose.runOnUiThread {
                val window = calendar.get().window
                window.decorView.dispatchConfigurationChanged(calendar.get().resources.configuration)
            }

            title.assertIsFocused().performTextInput("ner")
            title.assertTextContains("Dinner")
            assertEquals(icons, lightStatusBars())
        }
    }
}
