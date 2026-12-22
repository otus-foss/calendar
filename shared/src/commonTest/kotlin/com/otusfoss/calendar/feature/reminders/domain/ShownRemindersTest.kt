package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class ShownRemindersTest {
    private val store = InMemoryStringMapStore()
    private val shown = ShownReminders(store)
    private val now = Instant.parse("2026-10-14T11:40:00Z")

    private fun reminder(
        login: String,
        title: String,
    ): Reminder {
        val account = AccountKey(login, "a")
        val time = EventTime.wholeDays(LocalDate(2026, 10, 15))
        val event = Occurrence(OccurrenceKey(EventKey(account, title)), CalendarKey(account, "c"), title, time)
        return Reminder(event, 15.minutes, now, now + 1.days)
    }

    @Test
    fun whatWasShownIsKnownForAWeekAfterItsEventEnds() {
        val fair = reminder("studio", "Print fair")
        shown.add(listOf(fair), now)

        shown.add(emptyList(), now + 7.days)
        assertTrue(fair in shown, "its end may still move, and it must not sound again")

        shown.add(emptyList(), now + 8.days)
        assertFalse(fair in shown)
        assertEquals(emptyMap<String, String>(), store.read())
    }

    @Test
    fun removingALoginForgetsItsPartOnly() =
        runTest {
            val fair = reminder("studio", "Print fair")
            val dinner = reminder("home", "Dinner")
            shown.add(listOf(fair, dinner), now)

            shown.removed("studio")

            assertFalse(fair in shown)
            assertTrue(dinner in shown)
        }
}
