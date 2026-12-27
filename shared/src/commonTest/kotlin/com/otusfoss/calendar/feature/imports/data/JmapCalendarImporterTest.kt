package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.feature.imports.domain.FileImport
import com.otusfoss.calendar.feature.imports.domain.ImportCalendar
import com.otusfoss.calendar.feature.imports.domain.ImportResult
import com.otusfoss.calendar.feature.imports.domain.readCalendarFile
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.calendarText
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.vevent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class JmapCalendarImporterTest {
    private val device = TestDevice()
    private val server = device.alex
    private val account = server.accounts.getValue("a")
    private val new = ImportCalendar.New("Family", "teal")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private suspend fun TestScope.import(
        vararg events: String,
        into: ImportCalendar = new,
    ): ImportResult {
        val file = requireNotNull(readCalendarFile("family.ics", calendarText(*events)))
        val importer = JmapCalendarImporter(synced(), EmptyCoroutineContext)
        return importer.import(ALEX_ACCOUNT, listOf(FileImport(file, file.events, into)))
    }

    @Test
    fun eventsGoIntoANewCalendarAsTheServerReadsThem() =
        runTest {
            assertEquals(ImportResult(imported = 2), import(vevent("a", "Tea"), vevent("b", "Cake")))

            assertEquals(listOf("Tea", "Cake"), account.titles())
            val calendar = account.calendars.entries.single { it.value["name"] == JsonPrimitive("Family") }
            account.events.values.forEach { event ->
                assertEquals(JsonObject(mapOf(calendar.key to JsonPrimitive(true))), event["calendarIds"])
                assertEquals(JsonPrimitive(false), event["useDefaultAlerts"])
                assertFalse("method" in event)
            }
        }

    @Test
    fun eventsGoIntoACalendarThatIsThere() =
        runTest {
            import(vevent("a"), into = ImportCalendar.Existing("home"))

            assertEquals(setOf("home"), account.calendars.keys)
            assertEquals(1, account.events.size)
        }

    @Test
    fun aLargeFileGoesInPartsIntoOneCalendar() =
        runTest {
            val events = (1..250).map { vevent("e$it") }.toTypedArray()

            assertEquals(ImportResult(imported = 250), import(*events))
            assertEquals(3, server.files.uploads.size)
            assertEquals(1, server.calls("Calendar/set"))
        }

    @Test
    fun anEventTheServerHasIsNoFailure() =
        runTest {
            account.putEvent(JsonObject(mapOf("uid" to JsonPrimitive("a"), "title" to JsonPrimitive("Tea"))))

            assertEquals(ImportResult(imported = 1), import(vevent("a"), vevent("b")))
        }

    @Test
    fun whatTheServerCannotSaveIsCounted() =
        runTest {
            server.setError =
                { method, id -> "invalidProperties".takeIf { method == "CalendarEvent/set" && id == "new1" } }

            val result = import(vevent("a"), vevent("b"), vevent("no-start", start = null))

            assertEquals(ImportResult(imported = 1, failed = 2), result)
        }

    @Test
    fun aFileTheServerCannotUseLeavesNoEmptyCalendar() =
        runTest {
            assertEquals(ImportResult(failed = 1), import(vevent("a", start = null)))
            assertEquals(0, server.calls("Calendar/set"))
        }

    @Test
    fun aPartTheServerFailsOnDoesNotEndTheImport() =
        runTest {
            var parses = 0
            server.methodError = { method, _ ->
                "serverFail".takeIf { method == "CalendarEvent/parse" && ++parses == 1 }
            }

            val result = import(*(1..150).map { vevent("e$it") }.toTypedArray())

            assertEquals(ImportResult(imported = 50, failed = 100), result)
        }

    @Test
    fun withoutANetworkEverythingFails() =
        runTest {
            val devices = synced()
            val file = requireNotNull(readCalendarFile("f.ics", calendarText(vevent("a"))))
            server.offline = true

            val importer = JmapCalendarImporter(devices, EmptyCoroutineContext)

            assertEquals(
                ImportResult(failed = 1),
                importer.import(ALEX_ACCOUNT, listOf(FileImport(file, file.events, new))),
            )
        }

    @Test
    fun aServerThatReadsNoFilesSaysSo() =
        runTest {
            server.readsFiles = false

            assertEquals(ImportResult(failed = 1, unsupported = true), import(vevent("a")))
        }

    @Test
    fun theDeviceKnowsTheEventsOfTheAccount() =
        runTest {
            account.putEvent(JsonObject(mapOf("uid" to JsonPrimitive("a"))))

            assertEquals(setOf("a"), JmapCalendarImporter(synced()).knownUids(ALEX_ACCOUNT))
        }

    @Test
    fun aUidTheServerRefusesWithoutHavingTheEventCounts() =
        runTest {
            assertEquals(ImportResult(imported = 1, failed = 1), import(vevent("u".repeat(300)), vevent("b")))
        }

    @Test
    fun aPartTooLargeToUploadIsCutDownAndOneEventTooLargeIsPassedOver() =
        runTest {
            server.files.uploadLimit = 500
            val small = (1..4).map { vevent("e$it") }.toTypedArray()

            val result = import(vevent("big", "x".repeat(600)), *small)

            assertEquals(ImportResult(imported = 4, failed = 1), result)
            assertEquals(1, server.calls("Calendar/set"))
        }

    @Test
    fun eventsTheDeviceHadNotReadYetMakeNoCalendar() =
        runTest {
            account.putEvent(JsonObject(mapOf("uid" to JsonPrimitive("a"))))
            val file = requireNotNull(readCalendarFile("f.ics", calendarText(vevent("a"))))
            val importer = JmapCalendarImporter(start(device), EmptyCoroutineContext)

            val result = importer.import(ALEX_ACCOUNT, listOf(FileImport(file, file.events, new)))

            assertEquals(ImportResult(), result)
            assertEquals(0, server.calls("Calendar/set"))
        }

    @Test
    fun anEventOfAnEarlierFileMakesNoSecondCalendar() =
        runTest {
            val file = requireNotNull(readCalendarFile("f.ics", calendarText(vevent("a"))))
            val importer = JmapCalendarImporter(synced(), EmptyCoroutineContext)
            val twice = List(2) { FileImport(file, file.events, new) }

            assertEquals(ImportResult(imported = 1), importer.import(ALEX_ACCOUNT, twice))
            assertEquals(1, server.calls("Calendar/set"))
        }

    @Test
    fun aLoneDateTheAccountHasIsNotImportedAgain() =
        runTest {
            val date = mapOf("uid" to "a", "recurrenceId" to "2027-01-05T10:00:00")
            account.putEvent(JsonObject(date.mapValues { JsonPrimitive(it.value) }))

            assertEquals(ImportResult(), import(vevent("a", "Guest", "RECURRENCE-ID:20270105T100000Z")))
            assertEquals(0, server.calls("CalendarEvent/set"))
        }

    @Test
    fun guestsStayOnlyWithAnEventSomebodyElseOrganizes() =
        runTest {
            val guest = "ATTENDEE:mailto:bob@cal.test"

            import(
                vevent("none", "None", guest),
                vevent("mine", "Mine", "ORGANIZER:mailto:Alex@cal.test", guest),
                vevent("theirs", "Theirs", "ORGANIZER:mailto:nina@cal.test", guest),
            )

            val withGuests = account.events.values.filter { "participants" in it }
            assertEquals(listOf(JsonPrimitive("Theirs")), withGuests.map { it["title"] })
        }
}
