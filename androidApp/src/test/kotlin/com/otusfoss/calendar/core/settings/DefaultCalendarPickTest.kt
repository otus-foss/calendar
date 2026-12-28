package com.otusfoss.calendar.core.settings

import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.DefaultCalendarPick
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeSettingsRepository
import com.otusfoss.calendar.sample.SampleCalendars
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** A default calendar whose server answers long after it was picked. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCalendarPickTest {
    private val work = SampleCalendars.work.key
    private val gallery = SampleCalendars.gallery.key
    private val personal = SampleCalendars.personal.key
    private val calendars = FakeCalendarRepository(result = ChangeResult.Waiting)
    private val settings = FakeSettingsRepository(CalendarSettings(defaultCalendar = personal))

    @Test
    fun aPickTheServerTookIsNotTakenBackForARefusalAfterIt() =
        runTest {
            val pick = following()

            pick(gallery)
            pick(work)
            // Gallery was taken, Work turned down.
            answered(studioDefault = gallery)

            assertEquals(gallery, settings.settings.value.defaultCalendar)
        }

    @Test
    fun aPickTheServerTakesLaterStaysWhenTheDefaultChangesElsewhere() =
        runTest {
            val pick = following()

            pick(gallery)
            answered(studioDefault = gallery)
            answered(studioDefault = work)

            assertEquals(gallery, settings.settings.value.defaultCalendar)
        }

    @Test
    fun aRefusalWhileTheAppWasClosedIsTakenBackAtItsStart() =
        runTest {
            settings.change { it.copy(defaultCalendar = gallery, earlierDefaults = listOf(personal)) }

            following()

            assertEquals(personal, settings.settings.value.defaultCalendar)
            assertEquals(emptyList<CalendarKey?>(), settings.settings.value.earlierDefaults)
        }

    @Test
    fun twoRefusalsLeadBackToTheConfirmedDefault() =
        runTest {
            val family = CalendarKey(SampleCalendars.home, "family")
            val before =
                SampleCalendars.accounts.map {
                    if (it.key != SampleCalendars.home) it else it.copy(calendars = it.calendars + extra(family))
                }
            calendars.accounts.value = before
            val pick = following()

            pick(gallery)
            pick(family)
            // The server of the second pick answers first and refuses; the first one still waits.
            calendars.accounts.value = listOf(calendars.accounts.value!!.first(), before.last())
            runCurrent()
            assertEquals(gallery, settings.settings.value.defaultCalendar)
            calendars.accounts.value = before
            runCurrent()

            assertEquals(personal, settings.settings.value.defaultCalendar)
        }

    private fun extra(key: CalendarKey) = UserCalendar(key, "Family")

    /** Starts to follow the answers, and returns what picks a calendar and sends it. */
    private fun TestScope.following(): suspend (CalendarKey) -> Unit {
        val choice = DefaultCalendarPick(settings, calendars)
        backgroundScope.launch { choice.follow() }
        runCurrent()
        return { calendar ->
            choice.pick(calendar).invoke()
            runCurrent()
        }
    }

    /** The server has answered everything, and Studio's default is [studioDefault]. */
    private fun TestScope.answered(studioDefault: CalendarKey) {
        calendars.accounts.value =
            SampleCalendars.accounts.map { account: CalendarAccount ->
                if (account.key != SampleCalendars.studio) {
                    account
                } else {
                    val all = account.calendars.map { it.copy(accountDefault = it.key == studioDefault) }
                    account.copy(calendars = all)
                }
            }
        runCurrent()
    }
}
