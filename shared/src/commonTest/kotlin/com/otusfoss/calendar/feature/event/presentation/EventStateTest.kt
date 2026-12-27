package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.StoredEventRepository
import com.otusfoss.calendar.core.events.data.details
import com.otusfoss.calendar.core.events.data.guest
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.organizer
import com.otusfoss.calendar.core.events.data.people
import com.otusfoss.calendar.core.events.data.text
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.minutes

/** The page of a date of a weekly series, and what it asks before a change. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventStateTest {
    private val events = EventsDevice()
    private lateinit var repository: StoredEventRepository

    private suspend fun TestScope.opened(event: JsonObject): OccurrenceKey {
        events.server.putEvent(event, "s")
        repository = with(events) { synced() }
        return repository.listed()[1].key
    }

    private fun TestScope.page(
        key: OccurrenceKey,
        restored: List<String> = emptyList(),
    ): EventState {
        val calendars = StoredCalendarRepository(events.calendars, backgroundScope)
        val changes = ChangeToasts(ToastState(), backgroundScope, MutableStateFlow(true))
        return EventState(key, repository, calendars, backgroundScope, changes, restored).also { runCurrent() }
    }

    @Test
    fun aPickedRuleStillWaitsForItsScopeAfterTheScreenIsRebuilt() =
        runTest {
            val key = opened(standup())
            val first = page(key)
            first.setRepeat(Repeat.Daily)

            val again = page(key, first.saved())
            again.pickScope(checkNotNull(again.asking), SeriesScope.All)
            runCurrent()

            assertEquals(Repeat.Daily, repository.details(repository.listed().first().key).repeat)
        }

    @Test
    fun aPickedReminderStillWaitsForItsScopeAfterTheScreenIsRebuilt() =
        runTest {
            val key = opened(standup())
            val first = page(key)
            first.setReminders(listOf(5.minutes))

            val again = page(key, first.saved())
            again.pickScope(checkNotNull(again.asking), SeriesScope.All)
            runCurrent()

            assertEquals(listOf(5.minutes), repository.details(repository.listed().first().key).reminders)
        }

    @Test
    fun aReminderNeverSplitsASeriesWithAGuestOfAnotherDate() =
        runTest {
            val invited = people(organizer("alex@cal.test"), guest("nina@home.test", "accepted"))
            val later = JsonObject(mapOf("2026-10-28T09:30:00" to JsonObject(mapOf(invited))))
            val organized = "organizerCalendarAddress" to text("mailto:alex@cal.test")
            val page = page(opened(standup(organized, "recurrenceOverrides" to later)))

            page.setReminders(listOf(5.minutes))

            assertFalse(page.askingFollowing)
        }
}
