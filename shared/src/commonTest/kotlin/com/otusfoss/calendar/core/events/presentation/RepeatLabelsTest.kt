package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatLabelsTest {
    private val dayFirst = DateFormatter(DateFormatPreference.DayMonthYearDots, "de-CH")
    private val monthFirst = DateFormatter(DateFormatPreference.MonthDayYearSlashes, "en-US")
    private val start = LocalDate(2026, 10, 14)

    private fun name(
        repeat: Repeat,
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ) = dayFirst.formatRepeat(repeat, weekStart)

    private fun weekly(vararg days: DayOfWeek) = Repeat.Weekly(days.toSet())

    @Test
    fun theRulesTheAppMakesAreNamedByTheirPeriod() {
        assertEquals("Never", name(Repeat.Never))
        assertEquals("Every day", name(Repeat.Daily))
        assertEquals("Every week", name(weekly(DayOfWeek.WEDNESDAY)))
        assertEquals("Every month", name(Repeat.Monthly))
        assertEquals("Every year", name(Repeat.Yearly))
    }

    @Test
    fun mondayToFridayIsEveryWeekdayAndAllSevenIsEveryDay() {
        val weekdays = DayOfWeek.entries.take(5).toSet()

        assertEquals("Every weekday", name(Repeat.Weekly(weekdays)))
        assertEquals("Every weekday", name(Repeat.Weekly(weekdays), DayOfWeek.SUNDAY))
        assertEquals("Every day", name(Repeat.Weekly(DayOfWeek.entries.toSet())))
    }

    @Test
    fun severalDaysFollowTheWeeksFirstDay() {
        val days = weekly(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)

        assertEquals("Every Wednesday and Sunday", name(days, DayOfWeek.MONDAY))
        assertEquals("Every Sunday and Wednesday", name(days, DayOfWeek.SUNDAY))
        assertEquals("Every Sunday and Wednesday", name(days, DayOfWeek.SATURDAY))
        assertEquals(
            "Every Monday, Wednesday and Friday",
            name(weekly(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
        )
    }

    @Test
    fun aWeeklyRuleReadsBackFromItsFirstDay() {
        val wednesday = weekly(DayOfWeek.WEDNESDAY)

        assertEquals(
            "Every Wednesday from 14 October",
            dayFirst.formatRepeatLine(wednesday, start, DayOfWeek.MONDAY),
        )
        assertEquals(
            "Every Wednesday from October 14",
            monthFirst.formatRepeatLine(wednesday, start, DayOfWeek.SUNDAY),
        )
        assertEquals(
            "Every Monday and Wednesday from 14 October",
            dayFirst.formatRepeatLine(weekly(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY), start, DayOfWeek.MONDAY),
        )
        assertEquals(
            "Every weekday from 31 December",
            dayFirst.formatRepeatLine(
                Repeat.Weekly(DayOfWeek.entries.take(5).toSet()),
                LocalDate(2026, 12, 31),
                DayOfWeek.MONDAY,
            ),
        )
    }

    @Test
    fun aRuleTheAppCannotMakeSaysHowOften() {
        assertEquals("Every 2 days", name(Repeat.Custom(2, RepeatUnit.Day)))
        assertEquals("Every 2 weeks", name(Repeat.Custom(2, RepeatUnit.Week)))
        assertEquals("Every 3 months", name(Repeat.Custom(3, RepeatUnit.Month)))
        assertEquals("Every 4 years", name(Repeat.Custom(4, RepeatUnit.Year)))
    }

    @Test
    fun aCustomRuleNeverReadsAsOneTheAppMakes() {
        assertEquals("Every month, custom", name(Repeat.Custom(1, RepeatUnit.Month)))
        assertEquals("Every week, custom", name(Repeat.Custom(1, RepeatUnit.Week)))
    }

    @Test
    fun aWeeklyRuleThatEndsNamesItsDaysAsOneWithoutAnEndDoes() {
        val end = LocalDate(2027, 3, 3)
        val daily = Repeat.Custom(1, RepeatUnit.Week, until = end, days = DayOfWeek.entries.take(5).toSet())
        val two = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)

        assertEquals("Every weekday until 3 March 2027", name(daily))
        assertEquals("Every Monday and Wednesday, 6 times", name(Repeat.Custom(1, RepeatUnit.Week, null, 6, two)))
        assertEquals("Every week until 3 March 2027", name(daily.copy(days = setOf(DayOfWeek.WEDNESDAY))))
    }

    @Test
    fun aCustomRuleSaysWhenItEnds() {
        val until = Repeat.Custom(2, RepeatUnit.Week, until = LocalDate(2027, 3, 3))

        assertEquals("Every 2 weeks until 3 March 2027", name(until))
        assertEquals("Every 2 weeks until March 3, 2027", monthFirst.formatRepeat(until, DayOfWeek.SUNDAY))
        assertEquals("Every week, 5 times", name(Repeat.Custom(1, RepeatUnit.Week, times = 5)))
        assertEquals("Every 2 days, once", name(Repeat.Custom(2, RepeatUnit.Day, times = 1)))
    }
}
