package com.otusfoss.calendar.feature.search

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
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
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.feature.schedule.ScheduleScene
import com.otusfoss.calendar.sample.SampleEvents

// The steps a search test takes on the real Schedule.

private typealias Screen = AndroidComposeTestRule<*, MainActivity>

/** A grid or list, not the panel, which does not scroll. */
internal val scrollsDown =
    SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollAction()

/**
 * The Schedule with the search's own events: the shared month's filler ones are in neither its
 * pictures nor its counts.
 */
internal fun searchScene(
    view: ScheduleView = ScheduleView.Agenda,
    with: Map<OccurrenceKey, Set<Person>> = emptyMap(),
) = ScheduleScene(view, found = LiveSearch(SampleEvents.all.filterNot { it.title.endsWith(" time") }, with))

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
    searchField().performTextInput(text)
    settle()
}

internal fun Screen.searchField(): SemanticsNodeInteraction =
    onNode(hasSetTextAction() and hasContentDescription("Search events"))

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
