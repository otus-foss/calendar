package com.otusfoss.calendar.app.pages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.app.App
import com.otusfoss.calendar.app.CalendarServices
import com.otusfoss.calendar.firstRunDone
import com.otusfoss.calendar.openFromSidebar
import com.otusfoss.calendar.pressBack
import com.otusfoss.calendar.show
import com.otusfoss.calendar.waitForNode
import com.otusfoss.core.settings.domain.Contributor
import com.otusfoss.core.settings.domain.ContributorSource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reaching Contributors from Settings, which asks for the people only then. */
@RunWith(RobolectricTestRunner::class)
class ContributorsPageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var asked = 0

    @Test
    fun settingsOpensTheContributorsAndBackReturns() {
        val services = CalendarServices(createContributors = { people })
        val firstRun = firstRunDone()
        compose.show { App(services = services, firstRun = firstRun) }
        compose.openFromSidebar("Settings")
        assertEquals(0, asked)

        openContributors()
        compose.pressBack()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        openContributors()
        assertEquals(1, asked)
    }

    private fun openContributors() {
        compose.onNodeWithText("Contributors").performScrollTo().performClick()
        compose.waitForNode(hasContentDescription("mira-solberg, 12 contributions"))
    }

    private val people =
        object : ContributorSource {
            override suspend fun contributors(): List<Contributor> {
                asked++
                return listOf(Contributor("mira-solberg", 12, null))
            }

            override suspend fun picture(
                contributor: Contributor,
                size: Int,
            ): ByteArray? = null
        }
}
