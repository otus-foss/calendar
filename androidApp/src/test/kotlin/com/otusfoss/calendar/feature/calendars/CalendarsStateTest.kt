package com.otusfoss.calendar.feature.calendars

import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.domain.find
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.feature.calendars.presentation.CalendarsState
import com.otusfoss.calendar.sample.FakeCalendarRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarsStateTest {
    private val repository = FakeCalendarRepository()
    private val toasts = ToastState()
    private val gallery = SampleCalendars.gallery.key

    @Test
    fun hidingEveryCalendarKeepsEveryRow() =
        runTest {
            val state = state()

            SampleCalendars.accounts.calendars.forEach { state.setShown(it.key, false) }
            runCurrent()

            val calendars =
                repository.accounts.value
                    .orEmpty()
                    .calendars
            assertEquals(3, calendars.size)
            assertTrue(calendars.none { it.shown })
        }

    @Test
    fun aRefusedRenameGoesBackAndSaysSo() =
        runTest {
            repository.result = ChangeResult.Refused

            state().rename(gallery, "Exhibitions")
            runCurrent()

            assertEquals(
                "Gallery",
                repository.accounts.value
                    ?.find(gallery)
                    ?.name,
            )
            assertEquals(listOf("Couldn't save the calendar"), toasts.messages.map { it.text })
        }

    @Test
    fun aNameLosesTheSpacesAroundIt() =
        runTest {
            state().rename(gallery, "  Exhibitions ")
            runCurrent()

            assertEquals(
                "Exhibitions",
                repository.accounts.value
                    ?.find(gallery)
                    ?.name,
            )
        }

    @Test
    fun everyColorReadsBackAsItself() =
        runTest {
            val state = state()

            (FolderColor.entries - FolderColor.Default).forEach { color ->
                state.recolor(gallery, color)
                runCurrent()

                assertEquals(
                    color,
                    FolderColor.nearest(
                        repository.accounts.value
                            ?.find(gallery)
                            ?.color,
                    ),
                )
            }
        }

    @Test
    fun aNewCalendarTakesTheColorTheOthersUseLeast() =
        runTest {
            val state = state()

            // The samples are blue, teal, and orange.
            repeat(6) { state.create(SampleCalendars.home, "New $it") }
            runCurrent()

            val made =
                repository.accounts.value
                    .orEmpty()
                    .calendars
                    .filter { it.name.startsWith("New") }
                    .map { FolderColor.nearest(it.color) }
            val unused =
                listOf(FolderColor.Red, FolderColor.Yellow, FolderColor.Green, FolderColor.Purple, FolderColor.Pink)
            assertEquals(unused + FolderColor.Red, made)
        }

    @Test
    fun aRefusedNewCalendarSaysItCouldNotBeMade() =
        runTest {
            repository.result = ChangeResult.Refused

            state().create(SampleCalendars.home, "Print shop")
            runCurrent()

            assertEquals(listOf("Couldn't create the calendar"), toasts.messages.map { it.text })
        }

    private fun TestScope.state() =
        CalendarsState(repository, ChangeToasts(toasts, backgroundScope, MutableStateFlow(true)))
}
