package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** An open page holds a key that edits replace, on a weekly series on Wednesdays at 09:30. */
class FollowedKeyTest {
    private val events = EventsDevice()
    private lateinit var repository: StoredEventRepository

    private suspend fun TestScope.opened(): EventDraft {
        events.server.putEvent(stored("Standup", extra = arrayOf(rule("weekly"))), "s")
        repository = with(events) { synced() }
        return repository.details(repository.listed()[1].key).draft()
    }

    private suspend fun EventDraft.moveTo(
        time: EventTime,
        scope: SeriesScope = SeriesScope.All,
    ): ChangeResult = repository.save(copy(time = time), scope)

    private fun refuseChanges() {
        events.device.alex.setError = { _, _ -> "forbidden" }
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
