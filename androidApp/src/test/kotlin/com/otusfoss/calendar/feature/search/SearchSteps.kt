package com.otusfoss.calendar.feature.search

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.otusfoss.calendar.MainActivity

// The steps a search test takes on the real Schedule.

private typealias Screen = AndroidComposeTestRule<*, MainActivity>

/** The page's grid or list, not the panel, which does not scroll. */
private val scrollsDown =
    SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollAction()

/** Waits out the pause while typing and every motion of the panel. */
internal fun Screen.settle() {
    mainClock.advanceTimeBy(SETTLE_MILLIS)
    waitForIdle()
}

internal fun Screen.tap(description: String) {
    onNodeWithContentDescription(description).performClick()
    settle()
}

internal fun Screen.press(text: String) {
    onNodeWithText(text).performClick()
    settle()
}

/** Opens search and types [text]. */
internal fun Screen.searchFor(text: String) {
    tap("Search events")
    onNode(hasSetTextAction() and hasContentDescription("Search events")).performTextInput(text)
    settle()
}

/** How far down the page's grid or list stands. */
internal fun Screen.scrolled(): Float =
    onNode(scrollsDown)
        .fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange]
        .value()

internal fun Screen.scrollDown() {
    onNode(scrollsDown).performTouchInput { swipeUp() }
    settle()
}

private const val SETTLE_MILLIS = 2_000L
