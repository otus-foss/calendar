package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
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
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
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

    // The sheet opens on a Wednesday, as for one date that was moved off the series' day.
    private val mondays = Repeat.Weekly(setOf(DayOfWeek.MONDAY))

    private fun show(
        repeat: Repeat = Repeat.Never,
        theme: ThemeBase = ThemeBase.Otus,
    ) = compose.showSheet(theme) { close ->
        RepeatSheet(repeat, SampleEvents.day(14), { picked += it }, close)
    }

    private fun row(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun day(name: String) = compose.onNode(hasContentDescription(name) and isToggleable())

    private fun choose(label: String) = row(label).performScrollTo().performClick()

    private fun done() {
        compose.onNodeWithText("Done").performClick()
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
        day("Wednesday").assertIsOn()

        choose("Every day")

        compose.onNodeWithText("On").assertDoesNotExist()
    }

    @Test
    fun theLineReadsTheChosenDaysBackAndDoneReturnsThem() {
        show()
        choose("Every week")
        day("Monday").performClick()

        compose.onNodeWithText("Every Monday and Wednesday from 14 October").assertIsDisplayed()
        row("Every week").assertIsSelected()
        done()

        assertEquals(listOf(Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))), picked)
    }

    @Test
    fun theDayOfTheStartStaysChosen() {
        show(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
        day("Wednesday").performClick()

        day("Wednesday").assertIsOn()
        compose.onNodeWithText("Every Wednesday and Friday from 14 October").assertIsDisplayed()
    }

    @Test
    fun doneKeepsARuleThatRunsOnAnotherDayThanTheEvent() {
        show(mondays)

        day("Wednesday").assertIsOff()
        done()

        assertEquals(emptyList<Repeat>(), picked)
    }

    @Test
    fun aRuleThatRunsOnAnotherDayTakesOnlyTheTickedDays() {
        show(mondays)
        day("Friday").performClick()
        done()

        assertEquals(listOf<Repeat>(Repeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))), picked)
    }

    @Test
    fun theLastDayOfARuleStaysChosen() {
        show(mondays)
        day("Monday").performClick()
        day("Monday").assertIsOn()

        day("Friday").performClick()
        day("Monday").performClick()

        day("Monday").assertIsOff()
        day("Friday").assertIsOn()
    }

    @Test
    fun everyWeekInPlaceOfARuleWithAnEndKeepsItsDays() {
        show(Repeat.Custom(1, RepeatUnit.Week, times = 6, days = mondays.days))
        choose("Every week")
        done()

        assertEquals(listOf<Repeat>(mondays), picked)
    }

    @Test
    fun aRuleTheAppCannotMakeStandsFirstUntilAnotherIsPicked() {
        show(Repeat.Custom(2, RepeatUnit.Week))

        row("Every 2 weeks").assertIsSelected()
        compose.screenshot("sheet-repeat-other-app")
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
