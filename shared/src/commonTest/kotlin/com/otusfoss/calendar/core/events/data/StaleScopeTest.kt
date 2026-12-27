package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.events.domain.toDraft
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** Another device makes an event a series, or ends one, after a change of it was started here. */
class StaleScopeTest {
    private val events = EventsDevice()
    private val single = stored("Standup")
    private val series = stored("Standup", extra = arrayOf(rule("weekly")))

    private suspend fun changeElsewhere(event: JsonObject) {
        events.server.putEvent(event, "s")
        events.calendars.sync.refresh()
    }

    private suspend fun StoredEventRepository.titles() = listed().map { it.title }

    @Test
    fun aChangeOfASingleEventNeverGoesToASeries() =
        runTest {
            events.server.putEvent(single, "s")
            val repository = with(events) { synced() }
            val draft = repository.details(repository.listed().single().key).draft()
            changeElsewhere(series)

            assertEquals(ChangeResult.Refused, repository.save(draft.copy(title = "Retro")))

            assertEquals(listOf("Standup", "Standup", "Standup"), repository.titles())
        }

    @Test
    fun deletingASingleEventNeverDeletesASeries() =
        runTest {
            events.server.putEvent(single, "s")
            val repository = with(events) { synced() }
            val key = repository.listed().single().key
            changeElsewhere(series)

            assertEquals(ChangeResult.Refused, repository.delete(key).send())

            assertEquals(listOf("Standup", "Standup", "Standup"), repository.titles())
        }

    @Test
    fun aDeleteThatStillWaitsNeverDeletesASeries() =
        runTest {
            events.server.putEvent(single, "s")
            val repository = with(events) { synced() }
            val held = repository.delete(repository.listed().single().key)
            events.server.putEvent(series, "s")

            assertEquals(ChangeResult.Refused, held.send())

            assertEquals(listOf("Standup", "Standup", "Standup"), repository.titles())
        }

    @Test
    fun aChangeOfADateThatWentWithItsSeriesLeavesTheMeetingThatStays() =
        runTest {
            events.server.putEvent(series, "s")
            val repository = with(events) { synced() }
            val draft = repository.details(repository.listed()[1].key).draft().copy(title = "Retro")
            changeElsewhere(single)

            assertEquals(ChangeResult.Refused, repository.save(draft, SeriesScope.This))
            assertEquals(ChangeResult.Refused, repository.save(draft, SeriesScope.Following))

            assertEquals(listOf("Standup"), repository.titles())
        }

    @Test
    fun aChangeThatArrivesBetweenADraftAndItsSaveStays() =
        runTest {
            events.server.putEvent(single, "s")
            val repository = with(events) { synced() }
            val shown = repository.details(repository.listed().single().key)
            val draft = shown.toDraft().copy(reminders = listOf(15.minutes))
            changeElsewhere(JsonObject(single + ("title" to text("Retro"))))

            repository.save(draft)

            assertEquals(listOf("Retro"), events.server.titles())
            assertEquals(listOf(15.minutes), repository.details(repository.listed().single().key).reminders)
        }

    @Test
    fun aDateThatAnotherDeviceMovedIsNotSaidToBeDeleted() =
        runTest {
            events.server.putEvent(series, "s")
            val repository = with(events) { synced() }
            val key = repository.listed()[1].key
            changeElsewhere(JsonObject(series + ("start" to text("2026-10-14T10:30:00"))))

            assertEquals(ChangeResult.Refused, repository.delete(key, SeriesScope.This).send())

            assertEquals(3, repository.listed().size)
        }

    @Test
    fun aDateTheSeriesWasEndedBeforeIsDeletedAlready() =
        runTest {
            events.server.putEvent(series, "s")
            val repository = with(events) { synced() }
            val (_, second, third) = repository.listed().map { it.key }
            repository.delete(second, SeriesScope.Following).send()

            assertEquals(ChangeResult.Saved, repository.delete(third, SeriesScope.This).send())
        }
}
