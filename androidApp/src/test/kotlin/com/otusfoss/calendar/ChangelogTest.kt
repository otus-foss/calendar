package com.otusfoss.calendar

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.settings.domain.changelogDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Settings › Changelog with the file this build carries. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ChangelogTest {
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

    private val lines = File("../shared/src/commonMain/composeResources/files/changelog.txt").readLines()

    @Test
    fun everyLineOfTheFileIsAChange() {
        assertTrue(lines.isNotEmpty())
        val unread =
            lines.filter { line ->
                changelogDays(line)
                    .singleOrNull()
                    ?.changes
                    ?.single()
                    ?.changes
                    ?.size != 1
            }
        assertEquals(emptyList<String>(), unread)
        val days = changelogDays(lines.joinToString("\n")).map { it.date.toString() }
        assertEquals(lines.map { it.substringBefore(' ') }.distinct(), days)
    }

    @Test
    fun thePageOpensOnTheNewestDayAndScrollsToTheOldest() {
        compose.openFromSidebar("Settings")
        compose.onNodeWithText("Changelog").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText(heading(lines.first())))
        compose.onNodeWithText(heading(lines.first())).assertIsDisplayed()

        val oldest =
            changelogDays(lines.last())
                .single()
                .changes
                .single()
                .changes
                .single()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(oldest))
        compose.onNodeWithText(oldest).assertIsDisplayed()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Appearance").assertExists()
    }

    private fun heading(line: String): String =
        DateFormatter().formatLongDay(changelogDays(line).single().date, withYear = true, withWeekday = false)
}
