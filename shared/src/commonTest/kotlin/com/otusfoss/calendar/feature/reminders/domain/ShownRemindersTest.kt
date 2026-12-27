package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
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
    fun whatWasShownIsKnownForAWeekAfterItsEventEnds() =
        runTest {
            val fair = reminder("studio", "Print fair")
            shown.add(listOf(fair), emptyList(), now)

            shown.add(emptyList(), emptyList(), now + 7.days)
            assertTrue(fair in shown, "its end may still move, and it must not sound again")

            shown.add(emptyList(), emptyList(), now + 8.days)
            assertFalse(fair in shown)
            assertEquals(emptySet(), store.read().keys)
        }

    @Test
    fun aRemovalDuringACheckLeavesNothingOfTheLogin() =
        runTest {
            val racing = RacingStore(store)
            val shown = ShownReminders(racing)
            val fair = reminder("studio", "Print fair")
            shown.add(listOf(fair), emptyList(), now)
            // The removal starts after the check has read the store and before it writes it back.
            racing.afterRead = { launch(start = CoroutineStart.UNDISPATCHED) { shown.removed("studio") } }

            shown.add(listOf(reminder("home", "Dinner")), emptyList(), now)
            testScheduler.runCurrent()

            assertFalse(fair in shown)
        }

    @Test
    fun removingALoginForgetsItsPartOnly() =
        runTest {
            val fair = reminder("studio", "Print fair")
            val dinner = reminder("home", "Dinner")
            shown.add(listOf(fair, dinner), emptyList(), now)

            shown.removed("studio")

            assertFalse(fair in shown)
            assertTrue(dinner in shown)
        }

    @Test
    fun removingTheLoginOfACopyForgetsThatCopy() =
        runTest {
            val fair = reminder("studio", "Print fair")
            val copy = reminder("home", "Print fair")
            shown.add(listOf(fair.copy(copies = listOf(copy.occurrence.key))), emptyList(), now)

            shown.removed("home")

            assertTrue(fair in shown)
            assertFalse(copy in shown)
            assertFalse(store.read().any { (mark, value) -> "home" in mark || "home" in value })
        }

    /** Runs [afterRead] once, after the next read. */
    private class RacingStore(
        private val store: StringMapStore,
    ) : StringMapStore by store {
        var afterRead: (() -> Unit)? = null

        override fun read(): Map<String, String> {
            val read = store.read()
            val then = afterRead
            afterRead = null
            then?.invoke()
            return read
        }
    }
}
