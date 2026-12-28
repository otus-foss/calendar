package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class EventClashesTest {
    @Test
    fun onlyBusyAndShownEventsAtTheSameTimeClash() =
        runTest {
            val events = EventsDevice()
            events.server.addCalendar("Hidden", "hidden", "isVisible" to flag(false))
            listOf(
                stored("Itself"),
                stored("Overlap", "2026-10-14T10:00:00"),
                stored("Earlier", "2026-10-14T08:30:00"),
                stored("Free", extra = arrayOf("freeBusyStatus" to text("free"))),
                stored("Asked", extra = arrayOf(people(organizer("nina@home.test"), guest("alex@cal.test")))),
                stored("Unseen", extra = arrayOf("calendarIds" to JsonObject(mapOf("hidden" to flag(true))))),
                stored("Holiday", "2026-10-14T00:00:00", "P1D", zone = null, "showWithoutTime" to flag(true)),
            ).forEach { events.server.putEvent(it) }

            val repository = with(events) { synced() }

            assertEquals(listOf("Asked", "Overlap"), repository.clashing("Itself"))
        }

    @Test
    fun aSeriesDoesNotClashWithItself() =
        runTest {
            val events = EventsDevice()
            // Each shift runs an hour into the next one.
            events.server.putEvent(stored("Shift", duration = "PT25H", extra = arrayOf(rule("daily"))))

            val repository = with(events) { synced() }

            assertEquals(emptyList(), repository.clashing("Shift"))
        }

    @Test
    fun aCopyInAnotherAccountIsTheEventItself() =
        runTest {
            val events = EventsDevice(TestDevice(ALEX, NINA))
            events.server.putEvent(stored("Planning"), "e1")
            events.device.nina.accounts
                .getValue("a")
                .putEvent(stored("Planning"))

            val repository = with(events) { synced() }

            assertEquals(2, repository.listed().size)
            assertEquals(1, repository.listed().distinctBy { it.identity }.size)
            assertEquals(emptyList(), repository.clashes(hour(14, 9, 30), except = alexEvent("e1")).titles())
            assertEquals(listOf("Planning", "Planning"), repository.clashes(hour(14, 9, 30)).titles())
        }

    @Test
    fun aSharedCalendarMakesTheUserBusyOnlyWhereItSaysSo() =
        runTest {
            val events = EventsDevice()
            val nina = events.device.alex.account("b", "nina@cal.test", own = false)
            nina.addCalendar("Nina", "home")
            nina.addCalendar("Team", "team", "includeInAvailability" to text("all"))
            nina.addCalendar("Visits", "visits", "includeInAvailability" to text("attending"))
            val asked = people(organizer("nina@cal.test"), guest("alex@cal.test", "accepted"))
            listOf(
                stored("Dentist"),
                stored("Standup", extra = arrayOf(calendar("team"))),
                stored("Viewing", extra = arrayOf(calendar("visits"))),
                stored("Visit", extra = arrayOf(calendar("visits"), asked)),
            ).forEach { nina.putEvent(it) }
            events.server.putEvent(stored("Planning"))

            val repository = with(events) { synced() }

            assertEquals(listOf("Standup", "Visit"), repository.clashing("Planning"))
            assertEquals(
                listOf("Planning", "Standup", "Visit"),
                repository.listed().filter { it.busy }.map { it.title },
            )
        }

    private fun calendar(id: String) = "calendarIds" to JsonObject(mapOf(id to flag(true)))

    private suspend fun StoredEventRepository.clashing(title: String): List<String> {
        val event = titled(title)
        return clashes(event.time, event.key.event).titles()
    }

    private suspend fun Flow<List<Occurrence>>.titles(): List<String> = first().map { it.title }
}
