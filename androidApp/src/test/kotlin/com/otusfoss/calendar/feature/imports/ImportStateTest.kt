package com.otusfoss.calendar.feature.imports

import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.ImportCalendar
import com.otusfoss.calendar.feature.imports.domain.ImportResult
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.OpenedFiles
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.PlannedFile
import com.otusfoss.calendar.feature.imports.presentation.ImportState
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.FakeCalendarSync
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImportStateTest {
    private val importer = FakeCalendarImporter()
    private val sync = FakeCalendarSync()
    private val toasts = ToastState()
    private var opened = OpenedFiles(emptyList(), emptyList())

    private fun TestScope.state(read: suspend (List<PickedFile>) -> OpenedFiles = { opened }) =
        ImportState(
            importer,
            FakeCalendarRepository(),
            sync,
            toasts,
            backgroundScope,
            picker = { emptyList() },
            read,
        )

    private fun said() = toasts.messages.map { it.text }

    private fun planned(
        file: CalendarFile,
        target: ImportTarget,
    ) = PlannedFile(file, file.events, target)

    private fun TestScope.saysAfter(result: ImportResult): String {
        importer.result = result
        state().import(SampleCalendars.home, listOf(planned(calendarFile("F", 1), ImportTarget.NewCalendar)))
        runCurrent()
        return said().single()
    }

    @Test
    fun aFileOpensTheSheetAndOneThatCannotBeReadIsNamed() =
        runTest {
            opened = OpenedFiles(listOf(calendarFile("Family", 2)), listOf("photo.jpg"))
            val state = state()
            state.pick?.invoke()
            runCurrent()

            assertEquals(listOf("Family"), state.draft?.files?.map { it.name })
            assertEquals(listOf("Couldn't read photo.jpg"), said())
        }

    @Test
    fun aFileThatTakesLongerDoesNotReplaceOneOpenedAfterIt() =
        runTest {
            val slow = CompletableDeferred<OpenedFiles>()
            val small = OpenedFiles(listOf(calendarFile("Small", 1)), emptyList())
            val state = state { if (it.single().name == "large.ics") slow.await() else small }
            listOf("large.ics", "small.ics").forEach { name -> state.open { listOf(PickedFile(name, null)) } }
            runCurrent()
            state.dismiss()

            slow.complete(OpenedFiles(listOf(calendarFile("Large", 1)), emptyList()))
            runCurrent()

            assertNull(state.draft)
        }

    @Test
    fun aFileWithoutEventsOpensNothing() =
        runTest {
            opened = OpenedFiles(listOf(calendarFile("Empty", 0)), emptyList())
            val state = state()
            state.pick?.invoke()
            runCurrent()

            assertNull(state.draft)
            assertEquals(listOf("No events in Empty"), said())
        }

    @Test
    fun pickingNothingSaysNothing() =
        runTest {
            val state = state()
            state.pick?.invoke()
            runCurrent()

            assertNull(state.draft)
            assertEquals(emptyList<String>(), said())
        }

    @Test
    fun newCalendarsGetTheColorsThatAreUsedLeast() =
        runTest {
            val files = listOf("Family", "Trips", "Work").map { calendarFile(it, 1) }
            state().import(
                SampleCalendars.studio,
                listOf(
                    planned(files[0], ImportTarget.NewCalendar),
                    planned(files[1], ImportTarget.NewCalendar),
                    planned(files[2], ImportTarget.Existing(SampleCalendars.work.key)),
                    planned(files[2], ImportTarget.Nowhere),
                ),
            )
            runCurrent()

            val (account, imports) = importer.imported.single()
            assertEquals(SampleCalendars.studio, account)
            assertEquals(
                listOf(
                    ImportCalendar.New("Family", "red"),
                    ImportCalendar.New("Trips", "yellow"),
                    ImportCalendar.Existing("work"),
                ),
                imports.map { it.into },
            )
            assertEquals(1, sync.refreshes)
        }

    @Test
    fun aLongImportSyncsEachTimeItsEventsDoubled() =
        runTest {
            importer.saves = (100..1900 step 100).toList()
            state().import(SampleCalendars.home, listOf(planned(calendarFile("F", 2000), ImportTarget.NewCalendar)))
            runCurrent()

            // After 100, 200, 400, 800, and 1,600 events, and at the end.
            assertEquals(6, sync.refreshes)
        }

    @Test
    fun aNewCalendarKeepsTheColorOfItsFile() =
        runTest {
            val colors = listOf("#3d6fe3", "#3D6FE3FF", "Teal", "nonsense")
            state().import(
                SampleCalendars.home,
                colors.map { planned(calendarFile("F", 1, it), ImportTarget.NewCalendar) },
            )
            runCurrent()

            val (_, files) = importer.imported.single()
            assertEquals(
                listOf("#3d6fe3", "#3D6FE3", "teal"),
                files.dropLast(1).map { (it.into as ImportCalendar.New).color },
            )
            assertNotEquals("nonsense", (files.last().into as ImportCalendar.New).color)
        }

    @Test
    fun theToastSaysWhatBecameOfTheEvents() =
        runTest {
            assertEquals("Imported 1,660 events", saysAfter(ImportResult(imported = 1660)))
            assertEquals("Imported 1 event, couldn't import 3", saysAfter(ImportResult(imported = 1, failed = 3)))
            assertEquals("Couldn't import 3 events", saysAfter(ImportResult(failed = 3)))
            assertEquals("Everything is already here", saysAfter(ImportResult()))
            assertEquals(
                "This server can't read calendar files",
                saysAfter(ImportResult(failed = 3, unsupported = true)),
            )
        }
}
