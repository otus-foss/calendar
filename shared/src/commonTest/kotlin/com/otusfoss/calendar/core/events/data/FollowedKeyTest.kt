package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** An open page holds a key that edits replace, on a weekly series on Wednesdays at 09:30. */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowedKeyTest {
    private val events = EventsDevice()
    private val moves = EventMoves()
    private lateinit var repository: StoredEventRepository

    private suspend fun TestScope.opened(): EventDraft {
        events.server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"))), "s")
        repository = with(events) { synced(moves) }
        return repository.details(repository.listed()[1].key).draft()
    }

    /** The app ends behind the open page and starts again with what the page saved. */
    private fun TestScope.restart() {
        val saved = moves.saved()
        repository = with(events) { started(EventMoves().apply { restore(saved) }) }
    }

    private suspend fun EventDraft.moveTo(
        time: EventTime,
        scope: SeriesScope = SeriesScope.All,
    ): ChangeResult = repository.save(copy(time = time), scope)

    private fun refuseChanges() {
        events.device.alex.setError = { _, _ -> "forbidden" }
    }

    /** Another device gives the [date] of the series this [change]. */
    private suspend fun changeElsewhere(
        date: String,
        change: Pair<String, JsonElement>,
    ) {
        val overrides = JsonObject(mapOf(date to JsonObject(mapOf(change))))
        events.server.putEvent(
            JsonObject(events.server.events.getValue("s") + ("recurrenceOverrides" to overrides)),
            "s",
        )
        events.calendars.sync.refresh()
    }

    private suspend fun shownAt(key: OccurrenceKey?): EventTime? =
        key?.let {
            repository
                .event(it)
                .first()
                ?.occurrence
                ?.time
        }

    private suspend fun keyNow(key: OccurrenceKey?): OccurrenceKey =
        repository.details(checkNotNull(key)).occurrence.key

    @Test
    fun aRefusedMoveLeadsBackToTheOneBeforeIt() =
        runTest {
            val page = opened()
            page.moveTo(hour(21, 11))
            refuseChanges()

            val result = page.moveTo(hour(21, 12))

            assertEquals(ChangeResult.Refused, result)
            assertEquals(hour(21, 11), shownAt(page.key))
        }

    // The series has a date under the new key too, whether or not it was moved there.
    @Test
    fun aRefusedMoveByAWeekStaysOnItsDate() =
        runTest {
            val page = opened()
            refuseChanges()

            page.moveTo(hour(28, 9, 30))

            assertEquals(hour(21, 9, 30), shownAt(page.key))
        }

    @Test
    fun aMovedDateThatAnotherDeviceDeletesIsGone() =
        runTest {
            val page = opened()
            page.moveTo(hour(28, 9, 30))

            changeElsewhere("2026-10-28T09:30:00", "excluded" to flag(true))

            assertNull(shownAt(page.key))
        }

    @Test
    fun aMovedDateIsFollowedWhereAnotherDevicePutsIt() =
        runTest {
            val page = opened()
            page.moveTo(hour(28, 9, 30))

            changeElsewhere("2026-10-28T09:30:00", "start" to text("2026-10-29T12:00:00"))

            assertEquals(hour(29, 12), shownAt(page.key))
        }

    @Test
    fun theNextProcessFollowsTheSameEdits() =
        runTest {
            val page = opened()
            page.moveTo(hour(28, 9, 30))
            page.moveTo(hour(28, 11))

            restart()

            assertEquals(hour(28, 11), shownAt(page.key))
        }

    @Test
    fun aMoveThatIsRefusedAfterARestartLeadsBackToo() =
        runTest {
            val page = opened()
            events.device.alex.offline = true
            page.moveTo(hour(28, 9, 30))
            restart()
            assertEquals(hour(28, 9, 30), shownAt(page.key))
            events.device.alex.offline = false
            refuseChanges()

            events.calendars.sync.refresh()

            assertEquals(hour(21, 9, 30), shownAt(page.key))
        }

    @Test
    fun aKeyFromBetweenTwoSavesFollowsTheSecondOne() =
        runTest {
            val page = opened()
            page.moveTo(hour(21, 11))
            val between = keyNow(page.key)

            page.moveTo(hour(21, 12))

            assertEquals(hour(21, 12), shownAt(between))
            assertEquals(hour(21, 12), shownAt(page.key))
        }

    @Test
    fun aMoveThatKeepsTheKeyIsFollowedToo() =
        runTest {
            val page = opened()
            page.moveTo(hour(21, 11))
            page.moveTo(hour(21, 12), SeriesScope.This)
            val between = keyNow(page.key)
            refuseChanges()

            page.moveTo(hour(21, 13))

            assertEquals(hour(21, 12), shownAt(between))
            assertEquals(hour(21, 12), shownAt(page.key))
        }

    // The shortened series can arrive before the move away from it, which would read as a deletion.
    @Test
    fun aSplitNeverShowsItsDateAsGone() =
        runTest {
            val page = opened()
            val order = NewestFirst()
            val seen = mutableListOf<EventDetails?>()
            val open = StoredEventRepository(events.calendars, DeviceClock(zone = { ZURICH }), order, moves)
            val collecting = launch { open.event(checkNotNull(page.key)).toList(seen) }
            runCurrent()
            order.runAll()
            runCurrent()

            repository.save(page.copy(title = "Retro"), SeriesScope.Following)
            order.runAll()
            runCurrent()

            collecting.cancel()
            order.runAll()
            assertEquals(listOf("Standup", "Retro"), seen.map { it?.occurrence?.title })
        }

    @Test
    fun aDateMovedOntoAnotherIsStillTheOneThatOpens() =
        runTest {
            val page = opened()

            repository.save(page.copy(title = "Retro", time = hour(14, 9, 30)), SeriesScope.This)

            assertEquals("Retro", repository.details(checkNotNull(page.key)).occurrence.title)
            repository.delete(keyNow(page.key), SeriesScope.This).send()
            assertEquals(listOf(hour(14, 9, 30), hour(28, 9, 30)), repository.listed().map { it.time })
            assertEquals(listOf("Standup", "Standup"), repository.listed().map { it.title })
        }

    @Test
    fun aDateThatSharesItsTimeStaysOpenAfterAChangeForAll() =
        runTest {
            val page = opened()
            page.moveTo(hour(14, 9, 30), SeriesScope.This)
            val moved = repository.details(checkNotNull(page.key)).draft()

            repository.save(moved.copy(place = "Roof"))

            assertEquals(page.key, keyNow(page.key))
        }

    // Moved by a week, each date takes the key of the next one.
    @Test
    fun aKeyPickedAgainNamesTheDateThatHasItNow() =
        runTest {
            val page = opened()
            page.moveTo(hour(28, 9, 30))
            assertEquals(hour(28, 9, 30), shownAt(page.key))

            repository.picked(checkNotNull(page.key))
            val picked = repository.details(page.key).draft()
            repository.save(picked.copy(title = "Retro"), SeriesScope.This)

            assertEquals(hour(21, 9, 30), picked.time)
            assertEquals(listOf("Retro", "Standup"), repository.listed().map { it.title })
        }

    @Test
    fun aKeyThatNamesNothingNowStillLeadsToItsEvent() =
        runTest {
            val page = opened()
            page.moveTo(hour(21, 11))

            repository.picked(checkNotNull(page.key))

            assertEquals(hour(21, 11), shownAt(page.key))
        }

    @Test
    fun aSeriesMovedBackShowsUnderBothKeys() =
        runTest {
            val page = opened()
            page.moveTo(hour(21, 11))
            val between = keyNow(page.key)

            page.moveTo(hour(21, 9, 30))

            assertEquals(hour(21, 9, 30), shownAt(between))
            assertEquals(hour(21, 9, 30), shownAt(page.key))
        }
}

/** Holds what is dispatched until [runAll], which runs the newest first, as threads under load may. */
private class NewestFirst : CoroutineDispatcher() {
    private val waiting = ArrayDeque<Runnable>()

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        waiting += block
    }

    fun runAll() {
        while (waiting.isNotEmpty()) waiting.removeLast().run()
    }
}
