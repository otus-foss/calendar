package com.otusfoss.calendar.feature.exports

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.feature.exports.domain.CalendarExport
import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import com.otusfoss.calendar.feature.exports.presentation.ExportState
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExportStateTest {
    private val toasts = ToastState()
    private val asked = mutableListOf<List<CalendarKey>>()
    private val offered = mutableListOf<ExportedFile>()

    /** What the toasts say after an export of [events] events, null for none, whose dialog ends with [saved]. */
    private fun TestScope.saysAfter(
        events: Int?,
        saved: Boolean?,
    ): List<String> {
        val file = ExportedFile("Work.ics", ExportedFileType.Calendar, ByteArray(1))
        val exporter = { keys: List<CalendarKey> ->
            asked += keys
            events?.let { CalendarExport(file, it) }
        }
        val saver =
            CalendarFileSaver {
                offered += it
                saved
            }
        ExportState(exporter, toasts, backgroundScope, saver).export?.invoke(listOf(SampleCalendars.work.key))
        runCurrent()
        return toasts.messages.map { it.text }
    }

    @Test
    fun aSavedFileSaysHowManyEventsItHolds() =
        runTest {
            assertEquals(listOf("Exported 1,412 events"), saysAfter(events = 1412, saved = true))
            assertEquals(listOf("Exported 1 event"), saysAfter(events = 1, saved = true))
            assertEquals(List(2) { listOf(SampleCalendars.work.key) }, asked)
        }

    @Test
    fun aClosedDialogSaysNothing() =
        runTest {
            assertEquals(emptyList<String>(), saysAfter(events = 5, saved = null))
            assertEquals(1, offered.size)
        }

    @Test
    fun aFileThatCannotBeSavedOrMadeSaysSo() =
        runTest {
            assertEquals(listOf("Couldn't export your calendars"), saysAfter(events = 5, saved = false))
            offered.clear()
            assertEquals(listOf("Couldn't export your calendars"), saysAfter(events = null, saved = true))
            assertEquals(emptyList<ExportedFile>(), offered)
        }

    @Test
    fun aSecondExportWaitsForTheFirstDialog() =
        runTest {
            val dialog = CompletableDeferred<Boolean?>()
            val file = ExportedFile("Work.ics", ExportedFileType.Calendar, ByteArray(1))
            val saver =
                CalendarFileSaver {
                    offered += it
                    dialog.await()
                }
            val state = ExportState({ CalendarExport(file, 1) }, toasts, backgroundScope, saver)

            repeat(2) { state.export?.invoke(listOf(SampleCalendars.work.key)) }
            runCurrent()
            assertEquals(1, offered.size)

            dialog.complete(true)
            runCurrent()
            assertEquals(2, offered.size)
        }

    @Test
    fun withoutASaveDialogThereIsNoExport() =
        runTest {
            assertNull(ExportState({ null }, toasts, backgroundScope, saver = null).export)
        }
}
