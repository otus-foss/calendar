package com.otusfoss.calendar.app

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarVisibilityTest {
    private val visibility = CalendarVisibility()
    private var checks = 0

    @Test
    fun checksRunOnShowingAndEveryIntervalOnlyWhileShown() =
        runTest {
            backgroundScope.launch { checkWhileShown(visibility.shown, 30.seconds) { checks++ } }
            runCurrent()
            assertEquals(1, checks, "Calendar on screen checks at once")
            advanceTimeBy(31.seconds)
            assertEquals(2, checks)

            visibility.hide()
            advanceTimeBy(120.seconds)
            assertEquals(2, checks, "Nothing checks while Calendar is off screen")
            visibility.show()
            runCurrent()
            assertEquals(3, checks, "Coming back checks at once")
        }
}
