package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.patch
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The heavy work runs off the thread that asks for it, which in the app is the main one. */
class WorkContextTest {
    @Test
    fun syncingSendingAndChangingRunInTheWorkContext() =
        runTest {
            val work = MarkingDispatcher(StandardTestDispatcher(testScheduler))
            val cache = RecordingCache(work)
            val device = TestDevice(cache = cache)
            val lunch =
                device.alex.accounts
                    .getValue("a")
                    .putEvent(event("Lunch"))
            val calendars = device.start(backgroundScope, work)

            calendars.sync.refresh()
            assertEquals(setOf(true), cache.writesInWork.toSet(), "the sync")

            cache.writesInWork.clear()
            var builtInWork = false
            calendars.events.save {
                builtInWork = work.running
                patch(alexEvent(lunch), titled("Dinner"))
            }
            assertTrue(builtInWork, "the change")
            assertEquals(setOf(true), cache.writesInWork.toSet(), "the send")
        }

    @Test
    fun aSyncRunsApartFromWhatTheUserWaitsFor() =
        runTest {
            val syncing = MarkingDispatcher(StandardTestDispatcher(testScheduler))
            val cache = RecordingCache(syncing)
            val device = TestDevice(cache = cache)
            val lunch =
                device.alex.accounts
                    .getValue("a")
                    .putEvent(event("Lunch"))
            val calendars = device.start(backgroundScope, syncing = syncing)

            calendars.sync.refresh()
            assertEquals(setOf(true), cache.writesInWork.toSet(), "the sync")

            var builtInSync = false
            calendars.events.save {
                builtInSync = syncing.running
                patch(alexEvent(lunch), titled("Dinner"))
            }
            assertFalse(builtInSync, "the change")
        }

    /** Says whether the code now running was dispatched by it. */
    private class MarkingDispatcher(
        private val over: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        var running = false
            private set

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = over.dispatch(context, Runnable { marking(block) })

        private fun marking(block: Runnable) {
            running = true
            try {
                block.run()
            } finally {
                running = false
            }
        }
    }

    private class RecordingCache(
        private val work: MarkingDispatcher,
        private val cache: CalendarCache = InMemoryCalendarCache(),
    ) : CalendarCache by cache {
        val writesInWork = mutableListOf<Boolean>()

        override suspend fun write(
            loginId: String,
            changes: CacheWrite.() -> Unit,
        ) {
            writesInWork += work.running
            cache.write(loginId, changes)
        }
    }
}
