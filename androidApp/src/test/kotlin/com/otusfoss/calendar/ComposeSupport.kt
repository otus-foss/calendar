package com.otusfoss.calendar

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

private const val WAIT_MILLIS = 5_000L
private const val MENU_SETTLES = 1_000L

/** Draws [content] in place of what the activity drew. */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.show(content: @Composable () -> Unit) =
    runOnUiThread { activity.setContent(content = content) }

/** The device's back button or gesture. */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.pressBack() =
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }

/** Waits until [done]. Toasts run out meanwhile. */
internal fun ComposeTestRule.waitFor(done: () -> Boolean) =
    waitUntil(WAIT_MILLIS) {
        waitForIdle()
        done()
    }

internal fun ComposeTestRule.waitForNode(matcher: SemanticsMatcher) =
    waitUntil(WAIT_MILLIS) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

internal fun ComposeTestRule.waitForText(text: String) = waitForNode(hasText(text, substring = true))

/** Picks [action] in the menu of a held row, which takes no tap until it has stood still for a moment. */
internal fun ComposeTestRule.pickFromHeld(action: String) {
    mainClock.advanceTimeBy(MENU_SETTLES)
    onNodeWithText(action).performClick()
}

/** The back chevron at the top of a page or a first-run step. */
internal fun ComposeTestRule.chevronBack() = onNodeWithContentDescription("Back").performClick()

/** Opens the sidebar from the Schedule, then its [entry]: a row such as Invitations, or the Settings gear. */
internal fun ComposeTestRule.openFromSidebar(entry: String) {
    waitForNode(hasContentDescription("Open navigation"))
    onNodeWithContentDescription("Open navigation").performClick()
    val row = (hasText(entry) and isSelectable()) or hasContentDescription(entry)
    waitForNode(row)
    onNode(row).performClick()
}
