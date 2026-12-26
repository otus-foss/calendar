package com.otusfoss.calendar.feature.search

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.events.data.EventsDevice
import com.otusfoss.calendar.core.events.data.guest
import com.otusfoss.calendar.core.events.data.organizer
import com.otusfoss.calendar.core.events.data.people
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.search.presentation.SearchState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** When the search over the stored events does its work, which grows with every event. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchIndexTest {
    private val events = EventsDevice()
    private val work = CountedWork()

    private fun meeting(
        title: String,
        with: String,
    ) = stored(title, extra = arrayOf(people(organizer("alex@cal.test"), guest(with))))

    private suspend fun TestScope.starting(): SearchState {
        events.server.putEvent(meeting("Lunch", with = "nina@home.test"))
        with(events) { synced() }
        val calendars = StoredCalendarRepository(events.calendars, backgroundScope)
        return SearchState(events.searching(work), calendars.accounts, backgroundScope, DeviceClock()).also { settle() }
    }

    private suspend fun TestScope.change(
        title: String,
        with: String,
    ) {
        events.server.putEvent(meeting(title, with))
        events.calendars.sync.refresh()
        settle()
    }

    private fun TestScope.settle() {
        Snapshot.sendApplyNotifications()
        runCurrent()
        advanceTimeBy(1.seconds)
    }

    private fun SearchState.met() = everyone?.map { it.email }

    @Test
    fun aClosedSearchDoesNoWorkAtTheStartOrAfterAChange() =
        runTest {
            val state = starting()
            change("Dinner", with = "eli@home.test")
            assertEquals(0, work.runs)
            assertNull(state.everyone, "A closed search has not read who there is")

            state.open()
            settle()
            assertTrue(work.runs > 0)
            assertEquals(listOf("eli@home.test", "nina@home.test"), state.met())
        }

    @Test
    fun anOpenSearchFollowsChangesUntilItCloses() =
        runTest {
            val state = starting()
            state.open()
            settle()
            change("Dinner", with = "eli@home.test")
            assertEquals(listOf("eli@home.test", "nina@home.test"), state.met())

            state.close()
            settle()
            val runs = work.runs
            change("Breakfast", with = "ruby@home.test")
            assertEquals(runs, work.runs)
            // The last list stays for the next open.
            assertEquals(listOf("eli@home.test", "nina@home.test"), state.met())

            state.open()
            settle()
            assertEquals(listOf("eli@home.test", "nina@home.test", "ruby@home.test"), state.met())
        }

    @Test
    fun lettersTypedAsTheSearchOpensAreFound() =
        runTest {
            val state = starting()
            state.open()
            "lunch".indices.forEach { state.type("lunch".take(it + 1)) }
            settle()
            assertEquals("lunch", state.query.text)
            assertEquals(listOf("Lunch"), state.results.orEmpty().map { it.title })
        }
}

/** Runs what it is given at once and counts it. */
private class CountedWork : CoroutineDispatcher() {
    var runs = 0
        private set

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        runs++
        block.run()
    }
}
