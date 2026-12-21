package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.calendar.MainActivity
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.showSheet
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.calendar.screenshot
import com.otusfoss.core.dateformat.shortWeekday
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import kotlinx.datetime.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepeatSheetTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val picked = mutableListOf<Repeat>()

    private fun show(
        repeat: Repeat = Repeat.Never,
        theme: ThemeBase = ThemeBase.Otus,
    ) = compose.showSheet(theme) { close ->
        RepeatSheet(repeat, SampleEvents.day(14), { picked += it }, close) { chosen, onChange ->
            Weekdays(chosen, onChange)
        }
    }

    private fun row(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun day(label: String) = compose.onNode(hasText(label) and isToggleable())

    private fun choose(label: String) = row(label).performScrollTo().performClick()

    private fun done() {
        compose.onNodeWithContentDescription("Done").performClick()
        compose.waitForIdle()
    }

    @Test
    fun onlyAWeeklyRuleShowsTheWeekdays() {
        show()

        row("Never").assertIsSelected()
        compose.onNodeWithText("On").assertDoesNotExist()

        choose("Every week")

        compose.onNodeWithText("On").assertIsDisplayed()
        compose.onNodeWithText("Every Wednesday from 14 October").assertIsDisplayed()
        day("Wed").assertIsOn()

        choose("Every day")

        compose.onNodeWithText("On").assertDoesNotExist()
    }

    @Test
    fun theLineReadsTheChosenDaysBackAndDoneReturnsThem() {
        show()
        choose("Every week")
        day("Mon").performClick()

        compose.onNodeWithText("Every Monday and Wednesday from 14 October").assertIsDisplayed()
        row("Every week").assertIsSelected()
        done()

        assertEquals(listOf(Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))), picked)
    }

    @Test
    fun theDayOfTheStartStaysChosen() {
        show(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
        day("Wed").performClick()

        day("Wed").assertIsOn()
        compose.onNodeWithText("Every Wednesday and Friday from 14 October").assertIsDisplayed()
    }

    @Test
    fun aRuleTheAppCannotMakeStandsFirstUntilAnotherIsPicked() {
        show(Repeat.Custom(2, RepeatUnit.Week))

        row("Every 2 weeks").assertIsSelected()
        done()
        assertEquals(emptyList<Repeat>(), picked)

        show(Repeat.Custom(2, RepeatUnit.Week))
        choose("Every month")
        done()
        assertEquals(listOf<Repeat>(Repeat.Monthly), picked)
    }

    @Test
    fun aRuleTheAppMakesHasNoRowOfItsOwn() {
        show(Repeat.Yearly)

        assertEquals(5, compose.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
    }

    @Test
    fun doneWithoutAChangeReturnsNothing() {
        show(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)))
        done()

        assertEquals(emptyList<Repeat>(), picked)
    }

    @Test
    fun closingWithoutDoneKeepsTheRule() {
        show()
        choose("Every day")
        compose.onNodeWithContentDescription("Dismiss Repeat").performClick()
        compose.waitForIdle()

        assertEquals(emptyList<Repeat>(), picked)
    }

    @Test
    fun repeat() {
        show(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)))
        compose.screenshot("sheet-repeat")
    }

    @Test
    fun repeatInLight() {
        show(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)), ThemeBase.Light)
        compose.screenshot("sheet-repeat-light")
    }
}

/** Stands in for the weekday circles, which the app passes into the sheet. */
@Composable
private fun Weekdays(
    chosen: Set<DayOfWeek>,
    onChange: (Set<DayOfWeek>) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        DayOfWeek.entries.forEach { day ->
            val toggle =
                Modifier.toggleable(day in chosen) { on -> onChange(if (on) chosen + day else chosen - day) }
            Text(shortWeekday(day), toggle.heightIn(min = Sizes.touchTarget))
        }
    }
}
