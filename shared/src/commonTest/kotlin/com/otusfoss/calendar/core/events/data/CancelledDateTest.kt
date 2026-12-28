package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.data.patched
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** A change made without a connection to a date that another device changed meanwhile. */
class CancelledDateTest {
    private val events = EventsDevice()
    private val alex = events.device.alex
    private val server = events.server
    private lateinit var repository: StoredEventRepository

    private val named = JsonObject(mapOf("title" to text("Planning")))
    private val cancelled = JsonObject(mapOf("excluded" to flag(true)))

    /** A weekly series from 14 October, with these [dates] of its own. */
    private suspend fun TestScope.offline(vararg dates: Pair<String, JsonElement>) {
        val own = if (dates.isEmpty()) emptyArray() else arrayOf("recurrenceOverrides" to JsonObject(dates.toMap()))
        server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"), *own)), "s")
        repository = with(events) { synced() }
        alex.offline = true
    }

    private suspend fun change(
        week: Int,
        scope: SeriesScope = SeriesScope.This,
        edit: (EventDraft) -> EventDraft,
    ) = repository.edit(repository.listed()[week], scope, edit)

    private suspend fun rename(week: Int) = change(week) { it.copy(title = "Retro") }

    /** Another device gives [date] these [changes], and then this one is back. */
    private suspend fun elsewhere(
        date: String,
        changes: JsonObject,
    ) {
        server.changeDate("s", date, changes)
        reconnect()
    }

    private suspend fun reconnect() {
        alex.offline = false
        events.calendars.sync.refresh()
        assertEquals(false, events.calendars.sendWaiting())
    }

    private fun dates(): Map<String, JsonElement> =
        server.events
            .getValue("s")[DATES]
            ?.jsonObject
            .orEmpty()

    @Test
    fun aRenamedDateStaysCancelled() =
        runTest {
            offline(SECOND to named)
            rename(week = 2)

            elsewhere(THIRD, cancelled)

            assertEquals(mapOf(SECOND to named, THIRD to cancelled), dates())
            assertEquals(listOf("Standup", "Planning"), repository.listed().map { it.title })
        }

    @Test
    fun theFirstChangeOfASeriesKeepsWhatOthersCancelled() =
        runTest {
            offline()
            rename(week = 1)

            elsewhere(THIRD, cancelled)

            assertEquals(mapOf(SECOND to titled("Retro"), THIRD to cancelled), dates())
        }

    @Test
    fun aDateThatHadATitleStaysCancelled() =
        runTest {
            offline(SECOND to named)
            rename(week = 1)

            elsewhere(SECOND, cancelled)

            assertEquals(mapOf<String, JsonElement>(SECOND to cancelled), dates())
        }

    @Test
    fun twoChangesOfACancelledDateLeaveItCancelled() =
        runTest {
            offline(SECOND to named)
            rename(week = 2)
            change(week = 2) { it.copy(place = "Roof") }

            elsewhere(THIRD, cancelled)

            assertEquals(mapOf(SECOND to named, THIRD to cancelled), dates())
        }

    @Test
    fun aNameAndATimeFromTwoDevicesBothStay() =
        runTest {
            offline(SECOND to named)
            rename(week = 2)

            elsewhere(THIRD, JsonObject(mapOf("start" to text("2026-10-28T11:00:00"))))

            val both = JsonObject(mapOf("start" to text("2026-10-28T11:00:00"), "title" to text("Retro")))
            assertEquals(mapOf(SECOND to named, THIRD to both), dates())
        }

    @Test
    fun aDateIsDeletedHoweverItWasChangedElsewhere() =
        runTest {
            offline(SECOND to named)
            repository.delete(repository.listed()[2].key, SeriesScope.This).send()

            elsewhere(THIRD, titled("Retro"))

            assertEquals(mapOf(SECOND to named, THIRD to cancelled), dates())
        }

    @Test
    fun aMoveOfAllBringsNoCancelledDateBack() =
        runTest {
            offline(SECOND to named)
            change(week = 0, SeriesScope.All) { it.copy(time = hour(14, hour = 11)) }

            elsewhere(THIRD, cancelled)

            assertEquals(mapOf(SECOND to named, THIRD to cancelled), dates())
            assertEquals(2, repository.listed().size)
        }

    @Test
    fun aMoveOfAllTakesTheDatesItKnowsAlong() =
        runTest {
            offline(SECOND to named, THIRD to cancelled)
            change(week = 0, SeriesScope.All) { it.copy(time = hour(14, hour = 11)) }
            alex.offline = false

            events.calendars.sendWaiting()

            val moved = mapOf("2026-10-21T11:00:00" to named, "2026-10-28T11:00:00" to cancelled)
            assertEquals<Map<String, JsonElement>>(moved, dates())
        }

    @Test
    fun aDateCancelledBetweenReadingAndWritingStaysCancelled() =
        runTest {
            offline(SECOND to named)
            rename(week = 2)
            alex.offline = false
            var reads = 0
            alex.beforeAnswer = { methods ->
                if (methods == listOf("CalendarEvent/set", "CalendarEvent/get") && reads++ == 0) {
                    val exclusion = JsonObject(mapOf("$DATES/$THIRD" to cancelled))
                    server.putEvent(server.events.getValue("s").patched(exclusion), "s")
                }
            }

            assertEquals(true, events.calendars.sendWaiting(), "it is looked at again")
            events.calendars.sync.refresh()

            assertEquals(mapOf(SECOND to named, THIRD to cancelled), dates())
        }

    private fun titled(title: String) = JsonObject(mapOf("title" to text(title)))

    @Test
    fun deletingTheFutureTakesADateThatWasChangedElsewhere() =
        runTest {
            offline()
            repository.delete(repository.listed()[1].key, SeriesScope.Following).send()

            elsewhere(THIRD, JsonObject(mapOf("start" to text("2026-10-28T11:00:00"))))

            assertEquals(listOf("2026-10-14T09:30"), repository.listed().map { "${it.time.start}" })
        }

    @Test
    fun deletingTheFutureBringsNothingBackThatEndedEarlier() =
        runTest {
            offline()
            repository.delete(repository.listed()[2].key, SeriesScope.Following).send()
            server.putEvent(stored("Standup", extra = arrayOf(rule("weekly", "count" to number(1)))), "s")

            reconnect()

            assertEquals(listOf("2026-10-14T09:30"), repository.listed().map { "${it.time.start}" })
        }

    @Test
    fun aDateTheSeriesEndedBeforeIsNotBroughtBack() =
        runTest {
            offline()
            rename(week = 2)
            server.putEvent(stored("Standup", extra = arrayOf(rule("weekly", "count" to number(2)))), "s")

            reconnect()

            assertEquals(emptyMap(), dates())
            assertEquals(listOf("Standup", "Standup"), repository.listed().map { it.title })
        }

    @Test
    fun aMoveOfAllDoesNotBringAnOldTitleBack() =
        runTest {
            offline(SECOND to named)
            change(week = 0, SeriesScope.All) { it.copy(time = hour(14, hour = 11)) }

            elsewhere(SECOND, titled("Later"))

            assertEquals(mapOf<String, JsonElement>(SECOND to titled("Later")), dates())
        }

    @Test
    fun aSplitStillChangesTheRestOnceTheEarlierDatesAreCancelled() =
        runTest {
            offline()
            change(week = 1, SeriesScope.Following) { it.copy(title = "Retro") }

            elsewhere(FIRST, cancelled)

            assertEquals(listOf("Retro", "Retro"), repository.listed().map { it.title })
            assertEquals(false, "s" in server.events)
        }

    @Test
    fun deletingTheFutureTakesAllOnceTheEarlierDatesAreCancelled() =
        runTest {
            offline()
            repository.delete(repository.listed()[1].key, SeriesScope.Following).send()
            server.changeDate("s", SECOND, titled("Retro"))

            elsewhere(FIRST, cancelled)

            assertEquals(emptyMap(), server.events)
        }

    private companion object {
        const val DATES = "recurrenceOverrides"
        const val FIRST = "2026-10-14T09:30:00"
        const val SECOND = "2026-10-21T09:30:00"
        const val THIRD = "2026-10-28T09:30:00"
    }
}
