package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.feature.event.presentation.EventSaving
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventSavingTest {
    private val draft =
        EventDraft(calendar = SampleCalendars.work.key, time = EventTime.wholeDays(SampleEvents.day(20)))
    private val toasts = ToastState()
    private var reopened = 0

    private fun save(result: ChangeResult) =
        EventSaving(FakeEventRepository(result = result), toasts, TestScope(UnconfinedTestDispatcher()))
            .save(draft, SeriesScope.All) { reopened++ }

    @Test
    fun aRefusedSaveSaysSoAndOffersTheFormAgain() {
        save(ChangeResult.Refused)

        val toast = toasts.messages.single()
        assertEquals("Couldn't save the event", toast.text)
        requireNotNull(toast.action).onClick()
        assertEquals(1, reopened)
    }

    @Test
    fun aSavedOrWaitingChangeIsSilent() {
        save(ChangeResult.Saved)
        save(ChangeResult.Waiting)

        assertEquals(0, toasts.messages.size)
    }
}
