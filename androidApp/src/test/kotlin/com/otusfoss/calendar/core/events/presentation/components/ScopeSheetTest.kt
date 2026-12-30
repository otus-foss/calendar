package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.showSheet
import com.otusfoss.calendar.screenshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScopeSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val picked = mutableListOf<SeriesScope>()

    private fun show(
        title: String = "Save changes to",
        onlyThis: Boolean = true,
    ) = compose.showSheet { close -> ScopeSheet(title, { picked += it }, close, onlyThis) }

    private fun row(label: String) = compose.onNode(hasText(label) and hasClickAction())

    @Test
    fun aRowReturnsItsScopeAndClosesTheSheet() {
        listOf("Only this event", "This and future events", "All events").forEach { label ->
            show()
            row(label).performClick()
            compose.onNodeWithText("Save changes to").assertDoesNotExist()
        }

        assertEquals(listOf(SeriesScope.This, SeriesScope.Following, SeriesScope.All), picked)
    }

    @Test
    fun onlyThisEventIsLeftOutWhenItCannotApply() {
        show(onlyThis = false)

        compose.onNodeWithText("Only this event").assertDoesNotExist()
        row("This and future events").assertIsDisplayed()
        row("All events").assertIsDisplayed()
    }

    @Test
    fun closingTheSheetPicksNothing() {
        show()
        compose.onNodeWithContentDescription("Dismiss Save changes to").performClick()

        compose.onNodeWithText("Save changes to").assertDoesNotExist()
        assertEquals(emptyList<SeriesScope>(), picked)
    }

    @Test
    fun savingARepeatingEvent() {
        show()
        compose.screenshot("sheet-save-repeating")
    }

    @Test
    fun deletingARepeatingEvent() {
        show("Delete repeating event")
        compose.screenshot("sheet-delete-repeating")
    }
}
