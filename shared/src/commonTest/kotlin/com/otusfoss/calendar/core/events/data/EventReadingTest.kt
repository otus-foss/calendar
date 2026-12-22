package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventAccess
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.RepeatUnit
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.testing.rights
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

class EventReadingTest {
    private val events = EventsDevice()
    private val server = events.server

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = LocalDateTime(2026, 10, day, hour, minute)

    @Test
    fun aDeviceThatStartsAgainShowsItsEventsAtOnce() =
        runTest {
            server.putEvent(stored("Standup"))
            with(events) { synced() }
            events.device.alex.offline = true

            val restarted = with(events) { started() }

            assertEquals(listOf("Standup"), restarted.listed().map { it.title })
        }

    @Test
    fun aSeriesShowsEachOccurrenceWithItsKey() =
        runTest {
            server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"))), "s")
            val repository = with(events) { synced() }

            val listed = repository.listed()

            assertEquals(
                listOf("2026-10-14T09:30:00", "2026-10-21T09:30:00", "2026-10-28T09:30:00"),
                listed.map { it.key.recurrenceId },
            )
            assertTrue(listed.all { it.repeats })
            assertEquals(Repeat.Weekly(setOf(DayOfWeek.WEDNESDAY)), repository.details(listed[1].key).repeat)
        }

    @Test
    fun calledOffDraftAndDeclinedEventsAndHiddenCalendarsDoNotShow() =
        runTest {
            server.addCalendar("Hidden", "hidden", "isVisible" to flag(false))
            server.putEvent(stored("Kept"))
            server.putEvent(stored("Off", extra = arrayOf("status" to text("cancelled"))))
            server.putEvent(stored("Draft", extra = arrayOf("isDraft" to flag(true))))
            server.putEvent(
                stored(
                    "Declined",
                    extra = arrayOf(people(organizer("nina@home.test"), guest("alex@cal.test", "declined"))),
                ),
            )
            server.putEvent(
                stored("Unseen", extra = arrayOf("calendarIds" to JsonObject(mapOf("hidden" to flag(true))))),
            )
            val repository = with(events) { synced() }

            assertEquals(listOf("Kept"), repository.listed().map { it.title })
        }

    @Test
    fun anInvitationIsProposedAndNotBusyAndBelongsToItsOrganizer() =
        runTest {
            server.putEvent(
                stored(
                    "Planning",
                    extra =
                        arrayOf(
                            people(organizer("nina@home.test"), guest("ALEX@cal.test")),
                            "isOrigin" to flag(false),
                        ),
                ),
            )
            val repository = with(events) { synced() }

            val planning = repository.titled("Planning")
            val details = repository.details(planning.key)

            assertTrue(planning.awaitsAnswer)
            assertFalse(planning.busy)
            assertEquals(EventAccess(edit = false, answer = true), planning.access)
            assertEquals(listOf("nina@home.test", "ALEX@cal.test"), details.people.map { it.person.email })
            assertEquals(listOf(true, false), details.people.map { it.organizer })
            assertEquals(listOf(Answer.Accepted, null), details.people.map { it.answer })
            assertEquals(listOf(false, true), details.people.map { it.me })
        }

    @Test
    fun whoMayChangeAnEventFollowsTheCalendarAndTheOrganizer() =
        runTest {
            server.addCalendar("Team", "team", "myRights" to rights(mayRead = false))
            server.putEvent(stored("Alone"))
            server.putEvent(
                stored("Mine", extra = arrayOf(people(organizer("alex@cal.test"), guest("nina@home.test")))),
            )
            server.putEvent(stored("Locked", extra = arrayOf("calendarIds" to JsonObject(mapOf("team" to flag(true))))))
            server.putEvent(stored("Emptied", extra = arrayOf(people(organizer("alex@cal.test")))))
            server.putEvent(stored("Free", extra = arrayOf("freeBusyStatus" to text("free"))))
            val repository = with(events) { synced() }

            assertEquals(EventAccess(edit = true), repository.titled("Alone").access)
            assertEquals(EventAccess(edit = true), repository.titled("Mine").access)
            assertEquals(EventAccess(edit = false), repository.titled("Locked").access)
            assertEquals(emptyList(), repository.details(repository.titled("Emptied").key).people)
            assertFalse(repository.titled("Free").busy)
            assertTrue(repository.titled("Alone").busy)
        }

    @Test
    fun onlyDisplayAlertsBeforeTheStartRemindOwnOrTheCalendarsDefaults() =
        runTest {
            server.addCalendar(
                "Work",
                "work",
                "defaultAlertsWithTime" to JsonObject(mapOf("d" to alert("-PT5M"))),
                "defaultAlertsWithoutTime" to JsonObject(mapOf("d" to alert("-P1D"))),
            )
            val defaults =
                arrayOf(
                    "useDefaultAlerts" to flag(true),
                    "calendarIds" to JsonObject(mapOf("work" to flag(true))),
                )
            server.putEvent(
                stored(
                    "Own",
                    extra = arrayOf(alerts(alert("-P1D"), alert("-PT15M"), alert("PT10M"), alert("-PT1H", "email"))),
                ),
            )
            server.putEvent(stored("Timed", extra = defaults))
            server.putEvent(
                stored(
                    "Whole",
                    "2026-10-14T00:00:00",
                    "P1D",
                    zone = null,
                    extra = defaults + ("showWithoutTime" to flag(true)),
                ),
            )
            val repository = with(events) { synced() }

            suspend fun reminders(title: String): List<Duration> =
                repository.details(repository.titled(title).key).reminders

            assertEquals(listOf(15.minutes, 1.days), reminders("Own"))
            assertEquals(listOf(5.minutes), reminders("Timed"))
            assertEquals(listOf(1.days), reminders("Whole"))
        }

    @Test
    fun wholeDaysMissingDurationsAndOtherZonesReadOnTheDevicesClock() =
        runTest {
            server.putEvent(
                stored(
                    "Holiday",
                    "2026-10-14T00:00:00",
                    "P2D",
                    zone = null,
                    extra =
                        arrayOf("showWithoutTime" to flag(true)),
                ),
            )
            server.putEvent(stored("Instant", duration = null))
            server.putEvent(stored("Late", "2026-10-15T06:30:00", "PT1H", "Asia/Tokyo"))
            server.putEvent(stored("Change", "2026-10-25T02:30:00", "PT1H"))
            val repository = with(events) { synced() }

            assertEquals(
                EventTime.wholeDays(LocalDate(2026, 10, 14), LocalDate(2026, 10, 15)),
                repository.titled("Holiday").time,
            )
            assertEquals(EventTime(at(14, 9, 30), at(14, 9, 30)), repository.titled("Instant").time)
            assertEquals(EventTime(at(14, 23, 30), at(15, 0, 30)), repository.titled("Late").time)
            assertEquals(EventTime(at(25, 2, 30), at(25, 3, 30)), repository.titled("Change").time)
        }

    @Test
    fun aRuleTheFormCannotMakeReadsAsCustom() =
        runTest {
            server.putEvent(
                stored(
                    "Odd",
                    extra =
                        arrayOf(
                            rule(
                                "weekly",
                                "interval" to kotlinx.serialization.json.JsonPrimitive(2),
                            ),
                        ),
                ),
            )
            server.putEvent(
                stored("Early", "2026-10-14T00:30:00", zone = "Asia/Tokyo", extra = arrayOf(rule("weekly"))),
            )
            events.zone = TimeZone.of("Europe/Zurich")
            val repository = with(events) { synced() }

            assertEquals(Repeat.Custom(2, RepeatUnit.Week), repository.details(repository.titled("Odd").key).repeat)
            // Wednesday in Tokyo is still Tuesday here.
            assertEquals(
                Repeat.Weekly(setOf(DayOfWeek.TUESDAY)),
                repository.details(repository.titled("Early").key).repeat,
            )
        }
}
