package com.otusfoss.calendar.feature.imports.presentation

import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.feature.imports.data.JmapCalendarImporter
import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.PlannedFile
import com.otusfoss.calendar.feature.imports.domain.readCalendarFile
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.calendarText
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.vevent
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** An import of several parts, from the tap on Import to the events on the device. */
class EarlyEventsTest {
    private val device = TestDevice()
    private val server = device.alex
    private val account = server.accounts.getValue("a")
    private val toasts = ToastState()

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private fun file(
        name: String,
        events: Int,
    ): CalendarFile =
        requireNotNull(
            readCalendarFile("$name.ics", calendarText(*Array(events) { vevent("$name$it") })),
        )

    /** Imports [files] and returns once the last sync after it is done. */
    private suspend fun TestScope.import(
        devices: DeviceCalendars,
        vararg files: CalendarFile,
    ) {
        val importer = JmapCalendarImporter(devices, EmptyCoroutineContext)
        val calendars = StoredCalendarRepository(devices, backgroundScope)
        val work = Job()
        val scope = CoroutineScope(coroutineContext + work)
        ImportState(importer, calendars, devices.sync, toasts, scope, picker = null) { error("No file") }
            .import(ALEX_ACCOUNT, files.map { PlannedFile(it, it.events, ImportTarget.NewCalendar) })
        work.complete()
        work.join()
    }

    private fun said() = toasts.messages.single().text

    /** The `uid` of every event [devices] shows, each as often as it shows. */
    private fun shown(devices: DeviceCalendars): List<String> =
        devices.events.events.value
            .orEmpty()
            .values
            .mapNotNull { it.uid }
            .sorted()

    private fun saved(): List<String> =
        account.events.values
            .map { it.getValue("uid").toString().trim('"') }
            .sorted()

    /** Waits until exactly [count] events show, and fails the test by its time limit if they never do. */
    private suspend fun DeviceCalendars.awaitEvents(count: Int) {
        events.events.first { it.orEmpty().size == count }
    }

    /** Runs [act] before the server answers the [nth] request with [method]. */
    private fun before(
        method: String,
        nth: Int,
        act: suspend () -> Unit,
    ) {
        var asked = 0
        server.beforeAnswer = { names -> if (method in names && ++asked == nth) act() }
    }

    @Test
    fun theFirstEventsShowWhileTheRestIsStillSent() =
        runTest {
            val devices = synced()
            var saidMeanwhile = ""
            before("CalendarEvent/parse", nth = 2) {
                devices.awaitEvents(100)
                saidMeanwhile = said()
            }
            import(devices, file("e", 250))

            assertEquals("Importing…", saidMeanwhile)
            assertEquals("Imported 250 events", said())
            assertEquals(250, shown(devices).size)
            assertEquals(saved(), shown(devices))
        }

    @Test
    fun aSmallFileBeforeAnotherShowsFirst() =
        runTest {
            val devices = synced()
            before("CalendarEvent/parse", nth = 2) { devices.awaitEvents(5) }
            import(devices, file("a", 5), file("b", 5))

            assertEquals("Imported 10 events", said())
            assertEquals(saved(), shown(devices))
        }

    @Test
    fun anImportOfOnePartSyncsOnce() =
        runTest {
            val devices = synced()
            val before = server.calls("CalendarEvent/changes")
            import(devices, file("e", 100))

            assertEquals(1, server.calls("CalendarEvent/changes") - before)
            assertEquals(100, shown(devices).size)
        }

    @Test
    fun aSyncThatFailsLeavesTheImportAlone() =
        runTest {
            val devices = synced()
            var asked = 0
            server.methodError = { method, _ ->
                "serverUnavailable".takeIf { method == "CalendarEvent/changes" && ++asked == 1 }
            }
            import(devices, file("e", 250))

            assertEquals("Imported 250 events", said())
            assertEquals(saved(), shown(devices))
            assertEquals(null, devices.sync.status.value.problem)
        }

    @Test
    fun aSyncThatHangsDoesNotHoldUpTheImport() =
        runTest {
            val devices = synced()
            val lastPart = CompletableDeferred<Unit>()
            var parts = 0
            var syncs = 0
            server.beforeAnswer = { names ->
                if ("CalendarEvent/set" in names && ++parts == 3) lastPart.complete(Unit)
                if ("CalendarEvent/changes" in names && ++syncs == 1) lastPart.await()
            }
            import(devices, file("e", 250))

            assertEquals("Imported 250 events", said())
            assertEquals(saved(), shown(devices))
        }

    @Test
    fun aConnectionThatEndsHalfwayKeepsWhatWasSaved() =
        runTest {
            val devices = synced()
            before("CalendarEvent/parse", nth = 3) { server.offline = true }
            server.losesAnswer = { server.offline }
            import(devices, file("e", 450))

            assertEquals("Imported 200 events, couldn't import 250", said())

            server.offline = false
            server.losesAnswer = { false }
            devices.sync.refresh()

            assertEquals(200, shown(devices).size)
            assertEquals(saved(), shown(devices))
        }

    @Test
    fun whatTheServerRefusesIsCountedOnce() =
        runTest {
            val devices = synced()
            server.setError =
                { method, id -> "overQuota".takeIf { method == "CalendarEvent/set" && id == "new7" } }
            import(devices, file("e", 250))

            assertEquals("Imported 247 events, couldn't import 3", said())
            assertEquals(saved(), shown(devices))
        }
}
