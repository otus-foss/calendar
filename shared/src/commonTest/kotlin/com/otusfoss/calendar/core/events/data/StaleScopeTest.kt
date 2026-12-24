package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
