package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.core.calendars.data.StoredCalendarRepository
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.eventStateName
import com.otusfoss.calendar.feature.exports.domain.CalendarExport
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.NINA_HOME
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceCalendarExporterTest {
    private val device = TestDevice()
    private val account = device.alex.accounts.getValue("a")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private suspend fun DeviceCalendars.export(vararg calendars: CalendarKey): CalendarExport? =
        DeviceCalendarExporter(this, work = EmptyCoroutineContext).export(calendars.toList())

    private val CalendarExport.text: String get() = file.bytes.decodeToString()

    @Test
    fun oneCalendarIsAFileWithItsNameAndItsEventsAlone() =
        runTest {
            account.addCalendar("Work", "work")
            account.putEvent(event("Tea"))
            account.putEvent(event("Standup", calendar = "work"))

            val export = assertNotNull(synced().export(ALEX_HOME))

            assertEquals("Home.ics", export.file.name)
            assertEquals(ExportedFileType.Calendar, export.file.type)
            assertEquals(1, export.events)
            assertTrue("SUMMARY:Tea" in export.text)
            assertFalse("Standup" in export.text)
        }

    @Test
    fun changesThatWaitForTheServerAreInTheFile() =
        runTest {
            val id = account.putEvent(event("Tea"))
            val devices = synced()
            device.alex.offline = true
            StoredCalendarRepository(devices, backgroundScope).rename(ALEX_HOME, "Family")
            devices.events.save { patch(alexEvent(id), titled("Cake")) }

            val export = assertNotNull(devices.export(ALEX_HOME))

            assertEquals("Family.ics", export.file.name)
            assertTrue("SUMMARY:Cake" in export.text)
        }

    @Test
    fun anExportWaitsForEventsThatAreBeingSaved() =
        runTest {
            val cache = PausingCache()
            val slow = TestDevice(cache = cache)
            val devices = start(slow).also { it.sync.refresh() }
            val shared = slow.alex.account("b", "nina@cal.test", own = false)
            shared.addCalendar("Team", "team")
            shared.putEvent(event("Planning", calendar = "team"))
            slow.alex.sessionState++
            cache.pauseAfter = eventStateName("b")
            val sync = async { devices.sync.refresh() }
            cache.paused.await()

            val export = async { devices.export(CalendarKey(ALEX_ACCOUNT.copy(accountId = "b"), "team")) }
            testScheduler.runCurrent()
            cache.resume.complete(Unit)
            sync.await()

            assertEquals(1, assertNotNull(export.await()).events)
        }

    @Test
    fun aSharedCalendarTheUserCannotChangeIsExportedToo() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            shared.readOnly = true
            shared.addCalendar("Team", "team")
            shared.putEvent(event("Planning", calendar = "team"))

            val export = assertNotNull(synced().export(CalendarKey(ALEX_ACCOUNT.copy(accountId = "b"), "team")))

            assertTrue("SUMMARY:Planning" in export.text)
        }

    @Test
    fun nothingIsExportedBeforeTheEventsWereRead() =
        runTest {
            account.putEvent(event("Tea"))
            assertNull(start(device).export(ALEX_HOME))

            device.alex.methodError = { method, _ -> "serverFail".takeIf { method == "CalendarEvent/get" } }
            assertNull(synced().export(ALEX_HOME))

            device.alex.methodError = { _, _ -> null }
            assertNotNull(synced().export(ALEX_HOME))
        }

    @Test
    fun anAccountWhoseEventsFailedIsNotExportedAsEmpty() =
        runTest {
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            shared.addCalendar("Team", "team")
            shared.putEvent(event("Planning", calendar = "team"))
            device.alex.methodError = { method, arguments ->
                "serverFail".takeIf { method == "CalendarEvent/query" && "\"b\"" in arguments["accountId"].toString() }
            }
            val devices = synced()

            assertNull(devices.export(CalendarKey(ALEX_ACCOUNT.copy(accountId = "b"), "team")))
            assertNotNull(devices.export(ALEX_HOME))
        }

    @Test
    fun aCalendarThatIsGoneFailsRatherThanMissingInTheArchive() =
        runTest {
            val devices = synced()

            assertNull(devices.export(ALEX_HOME, CalendarKey(ALEX_ACCOUNT, "gone")))
            assertNull(devices.export(NINA_HOME))
            assertNull(devices.export())
        }
}

/** Holds the write that first saves [pauseAfter], before what it saved shows. */
private class PausingCache(
    private val cache: CalendarCache = InMemoryCalendarCache(),
) : CalendarCache by cache {
    var pauseAfter: String? = null
    val paused = CompletableDeferred<Unit>()
    val resume = CompletableDeferred<Unit>()

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        cache.write(loginId, changes)
        val name = pauseAfter ?: return
        if (cache.value(loginId, name) != null && paused.complete(Unit)) resume.await()
    }
}
