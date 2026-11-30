package com.otusfoss.calendar

import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage

/**
 * Compares the screen once idle against `src/test/screenshots/<name>.png`; `-Proborazzi.record`
 * writes it instead. Every Calendar screenshot test captures through this, so all shots frame the
 * same way.
 */
@OptIn(ExperimentalRoborazziApi::class)
internal fun AndroidComposeTestRule<*, *>.screenshot(name: String) {
    waitForIdle()
    captureScreenRoboImage("src/test/screenshots/$name.png")
}
