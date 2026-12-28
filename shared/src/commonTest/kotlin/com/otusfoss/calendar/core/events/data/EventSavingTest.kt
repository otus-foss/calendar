package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.rights
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class EventSavingTest {
    private val events = EventsDevice()
    private val server = events.server
    private val nina = Person("nina@home.test", "Nina Rossi")

    private fun serverEvent(id: String): JsonObject = server.events.getValue(id)

    @Test
    fun aNewEventIsWrittenInTheDevicesZoneWithItsOwnReminders() =
        runTest {
            val repository = with(events) { synced() }
            val draft =
                EventDraft(calendar = ALEX_HOME, title = "Lunch", time = hour(14, 12), reminders = listOf(15.minutes))

            assertEquals(ChangeResult.Saved, repository.save(draft))

            val written = server.events.values.single()
            assertEquals("2026-10-14T12:00:00", written.string("start"))
            assertEquals("PT1H", written.string("duration"))
            assertEquals("Europe/Zurich", written.string("timeZone"))
            assertEquals(flag(false), written["useDefaultAlerts"])
            assertNull(written["organizerCalendarAddress"])
            assertEquals(listOf(15.minutes), repository.details(repository.titled("Lunch").key).reminders)
        }

    @Test
    fun theFirstPersonMakesTheUserTheOrganizerAndTheServerTellsThem() =
        runTest {
            val repository = with(events) { synced() }
            val sets = events.recordSets()
            val draft = EventDraft(calendar = ALEX_HOME, title = "Review", time = hour(14, 12), people = listOf(nina))

            repository.save(draft)

            val written = server.events.values.single()
            assertEquals("mailto:alex@cal.test", written.string("organizerCalendarAddress"))
            val review = repository.details(repository.titled("Review").key)
            assertEquals(listOf("alex@cal.test", "nina@home.test"), review.people.map { it.person.email })
            assertEquals(true, sets.single().telling())
        }

    @Test
    fun onlyWhatChangedIsWrittenAndUnknownPropertiesStay() =
        runTest {
            server.putEvent(stored("Talk", extra = arrayOf("example.com/mood" to text("calm"))), "t")
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            repository.edit(repository.titled("Talk")) { it.copy(title = "Keynote") }

            assertEquals(setOf("title"), sets.single().patch().keys)
            assertEquals("calm", serverEvent("t").string("example.com/mood"))
            assertEquals(false, sets.single().telling())
        }

    @Test
    fun invitingSomeoneKeepsTheUsersOtherAddressAmongTheGuests() =
        runTest {
            server.addresses = listOf("alex@cal.test", "other@cal.test")
            val guests = people(organizer("alex@cal.test"), guest("other@cal.test", "accepted"))
            server.putEvent(stored("Review", extra = arrayOf(guests)), "r")
            val repository = with(events) { synced() }

            repository.edit(repository.titled("Review")) { it.copy(people = listOf(nina)) }

            assertEquals(
                listOf("alex@cal.test", "other@cal.test", "nina@home.test"),
                repository.details(repository.titled("Review").key).people.map { it.person.email },
            )
        }

    @Test
    fun savingWhatIsThereSendsNothing() =
        runTest {
            server.putEvent(stored("Change", "2026-10-25T02:30:00"))
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            assertEquals(ChangeResult.Saved, repository.edit(repository.titled("Change")) { it })

            assertEquals(emptyList(), sets)
        }

    @Test
    fun anEventInAnotherZoneKeepsItWhenItsTimeMoves() =
        runTest {
            server.putEvent(stored("Call", "2026-10-14T18:00:00", zone = "Asia/Tokyo"), "c")
            val repository = with(events) { synced() }

            repository.edit(repository.titled("Call")) { it.copy(time = hour(14, 12)) }

            assertEquals("Asia/Tokyo", serverEvent("c").string("timeZone"))
            assertEquals("2026-10-14T19:00:00", serverEvent("c").string("start"))
            assertEquals(hour(14, 12), repository.titled("Call").time)
        }

    @Test
    fun allDayAndBackSwitchesTheZoneAndTheLength() =
        runTest {
            server.putEvent(stored("Offsite"), "o")
            val repository = with(events) { synced() }
            val days = EventTime.wholeDays(LocalDate(2026, 10, 14), LocalDate(2026, 10, 15))

            repository.edit(repository.titled("Offsite")) { it.copy(time = days) }

            assertEquals(flag(true), serverEvent("o")["showWithoutTime"])
            assertEquals("P2D", serverEvent("o").string("duration"))
            assertNull(serverEvent("o")["timeZone"])

            repository.edit(repository.titled("Offsite")) { it.copy(time = hour(14, 9)) }

            assertEquals(flag(false), serverEvent("o")["showWithoutTime"])
            assertEquals("PT1H", serverEvent("o").string("duration"))
            assertEquals("Europe/Zurich", serverEvent("o").string("timeZone"))
        }

    @Test
    fun aNewTimeAsksEveryoneButTheOrganizerAgain() =
        runTest {
            val guests = people(organizer("alex@cal.test"), guest("nina@home.test", "accepted"))
            server.putEvent(stored("Review", extra = arrayOf(guests)), "r")
            val repository = with(events) { synced() }
            val sets = events.recordSets()

            repository.edit(repository.titled("Review")) { it.copy(time = hour(14, 15)) }

            val participants = serverEvent("r").getValue("participants").jsonObject
            assertEquals("accepted", participants.getValue("p0").jsonObject.string("participationStatus"))
            assertEquals("needs-action", participants.getValue("p1").jsonObject.string("participationStatus"))
            assertEquals(true, sets.single().telling())
        }

    @Test
    fun aNewReminderTellsNobodyAndIsEmittedByItself() =
        runTest {
            val guests = people(organizer("alex@cal.test"), guest("nina@home.test"))
            server.putEvent(stored("Review", extra = arrayOf(guests)))
            val repository = with(events) { synced() }
            val key = repository.titled("Review").key
            val sets = events.recordSets()

            repository.edit(repository.titled("Review")) { it.copy(reminders = listOf(5.minutes)) }

            assertEquals(
                listOf(5.minutes),
                repository.event(key).first { it?.reminders?.isNotEmpty() == true }?.reminders,
            )
            assertEquals(false, sets.single().telling())
        }

    @Test
    fun aGuestMaySetTheirReminderButNothingElse() =
        runTest {
            val guests = people(organizer("nina@home.test"), guest("alex@cal.test"))
            server.putEvent(stored("Planning", extra = arrayOf(guests, "isOrigin" to flag(false))), "p")
            val repository = with(events) { synced() }
            val planning = repository.titled("Planning")

            assertEquals(ChangeResult.Refused, repository.edit(planning) { it.copy(title = "Mine now") })
            assertEquals(ChangeResult.Saved, repository.edit(planning) { it.copy(reminders = listOf(5.minutes)) })

            assertEquals("Planning", serverEvent("p").string("title"))
        }

    @Test
    fun aReadOnlyCalendarTakesNoChange() =
        runTest {
            server.addCalendar("Team", "team", "myRights" to rights(mayRead = false))
            server.putEvent(stored("Locked", extra = arrayOf("calendarIds" to JsonObject(mapOf("team" to flag(true))))))
            val repository = with(events) { synced() }
            val sets = events.recordSets()
            val locked = repository.titled("Locked")

            assertEquals(ChangeResult.Refused, repository.edit(locked) { it.copy(title = "Open") })
            val moved = repository.edit(locked) { it.copy(calendar = ALEX_HOME) }

            assertEquals(ChangeResult.Refused, moved)
            assertEquals(emptyList(), sets)
        }

    @Test
    fun offlineAChangeShowsAtOnceAndGoesOutLater() =
        runTest {
            server.putEvent(stored("Talk"), "t")
            val repository = with(events) { synced() }
            val talk = repository.titled("Talk")
            events.device.alex.offline = true

            assertEquals(ChangeResult.Waiting, repository.edit(talk) { it.copy(title = "Keynote") })
            assertEquals(listOf("Keynote"), repository.listed().map { it.title })

            events.device.alex.offline = false
            events.calendars.sendWaiting()
            assertEquals("Keynote", serverEvent("t").string("title"))
        }

    @Test
    fun aRefusedChangeIsTakenBack() =
        runTest {
            server.putEvent(stored("Talk"), "t")
            val repository = with(events) { synced() }
            val key = repository.titled("Talk").key
            events.device.alex.setError = { _, _ -> "forbidden" }

            assertEquals(
                ChangeResult.Refused,
                repository.edit(repository.titled("Talk")) { it.copy(time = hour(14, 15)) },
            )

            assertEquals(hour(14, 9, 30), repository.details(key).occurrence.time)
        }

    @Test
    fun anotherCalendarOfTheAccountKeepsTheKey() =
        runTest {
            server.addCalendar("Work", "work")
            server.putEvent(stored("Talk"), "t")
            val repository = with(events) { synced() }
            val talk = repository.titled("Talk")

            repository.edit(talk) { it.copy(calendar = CalendarKey(ALEX_HOME.account, "work")) }

            assertEquals(setOf("work"), serverEvent("t").getValue("calendarIds").jsonObject.keys)
            assertEquals(talk.key, repository.titled("Talk").key)
        }

    @Test
    fun anotherAccountGetsANewEventAndTheOldKeyFollowsIt() =
        runTest {
            val shared = events.device.alex.account("b", "team@cal.test", own = false)
            shared.addCalendar("Team", "team")
            server.putEvent(stored("Talk"), "t")
            val repository = with(events) { synced() }
            val old = repository.titled("Talk").key

            repository.edit(repository.titled("Talk")) {
                it.copy(calendar = CalendarKey(ALEX_HOME.account.copy(accountId = "b"), "team"))
            }

            assertEquals(emptyList(), server.titles())
            assertEquals(
                "uid-Talk",
                shared.events.values
                    .single()
                    .string("uid"),
            )
            val now = repository.event(old).first { it?.occurrence?.key != old }
            assertEquals(
                "b",
                now
                    ?.occurrence
                    ?.key
                    ?.event
                    ?.account
                    ?.accountId,
            )
        }

    @Test
    fun anEventOfTwoCalendarsMovesToTheOneThatIsPicked() =
        runTest {
            server.addCalendar("Work", "work")
            val both = JsonObject(mapOf("home" to flag(true), "work" to flag(true)))
            server.putEvent(stored("Talk", extra = arrayOf("calendarIds" to both)), "t")
            val repository = with(events) { synced() }
            val talk = repository.titled("Talk")
            val other = if (talk.calendar.id == "home") "work" else "home"

            repository.edit(talk) { it.copy(calendar = it.calendar.copy(id = other)) }

            assertEquals(JsonObject(mapOf(other to flag(true))), serverEvent("t")["calendarIds"])
        }
}
