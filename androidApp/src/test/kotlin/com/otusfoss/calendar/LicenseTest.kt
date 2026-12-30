package com.otusfoss.calendar

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Settings › License in the app as the device starts it, with the list of software this build carries. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class LicenseTest {
    /** Runs before the activity starts, so the app opens past the first run. */
    @get:Rule(order = 0)
    val firstRunDone =
        object : ExternalResource() {
            override fun before() {
                ApplicationProvider.getApplicationContext<Context>().firstRunChoice().write("true")
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theSourceCodeOpensInTheBrowser() {
        openLicense()
        compose.onNodeWithText("Source code").performClick()

        val asked = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, asked.action)
        assertEquals("https://github.com/otus-foss/calendar", asked.dataString)
    }

    @Test
    fun aLicenseLeadsBackOneStepAtATimeAndSurvivesTheActivityBeingRecreated() {
        openLicense()
        compose.onNodeWithText("Other software").performClick()
        compose.waitUntilExactlyOneExists(hasText("AndroidX"), WAIT_MILLIS)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("OkHttp"))
        compose.onNodeWithText("OkHttp").performClick()
        compose.waitUntilExactlyOneExists(hasText(COPYRIGHT), WAIT_MILLIS)

        compose.activityRule.scenario.recreate()

        compose.waitUntilExactlyOneExists(hasText(COPYRIGHT), WAIT_MILLIS)
        compose.pressBack()
        compose.waitUntilExactlyOneExists(hasText("AndroidX") or hasText("Okio"), WAIT_MILLIS)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntilExactlyOneExists(hasText("Source code"), WAIT_MILLIS)
        compose.pressBack()
        compose.onNodeWithText("Appearance").assertExists()
    }

    private fun openLicense() {
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("License").performScrollTo().performClick()
        compose.waitUntilExactlyOneExists(hasText("Source code"), WAIT_MILLIS)
    }

    private companion object {
        // The text comes from a background thread, which a busy machine can keep waiting for seconds.
        const val WAIT_MILLIS = 20_000L

        const val COPYRIGHT = "Copyright 2019 Square, Inc."
    }
}
