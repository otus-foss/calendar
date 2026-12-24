package com.otusfoss.calendar.feature.event

import com.otusfoss.calendar.core.events.domain.EventDraft
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.RefusedForm
import com.otusfoss.calendar.core.sync.domain.RefusedForms
import com.otusfoss.calendar.feature.event.presentation.EventSaving
import com.otusfoss.calendar.sample.FakeEventRepository
import com.otusfoss.calendar.sample.SampleCalendars
import com.otusfoss.calendar.sample.SampleEvents
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventSavingTest {
    private val draft =
        EventDraft(calendar = SampleCalendars.work.key, time = EventTime.wholeDays(SampleEvents.day(20)))
    private val toasts = ToastState()
    private val refused = KeptForms()
    private val work = CoroutineScope(UnconfinedTestDispatcher())
    private val reopened = mutableListOf<List<String>>()

    private fun saving(result: ChangeResult = ChangeResult.Saved) =
        EventSaving(FakeEventRepository(result = result), refused, toasts, work) { reopened += it }

    private fun offer() = work.launch { saving().offerRefused() }

    @After
    fun stop() = work.cancel()

    @Test
    fun aRefusedFormSaysSoAndOpensAgain() {
        offer()
        refused.all.value = listOf(RefusedForm("1", "alex", listOf("Lunch")))

        val toast = toasts.messages.single()
        assertEquals("Couldn't save the event", toast.text)
        requireNotNull(toast.action).onClick()

        assertEquals(listOf(listOf("Lunch")), reopened)
        assertEquals(emptyList<RefusedForm>(), refused.all.value)
        assertEquals(0, toasts.messages.size)
    }

    @Test
    fun aRefusedFormThatIsPutAwayIsNotKept() {
        offer()
        refused.all.value = listOf(RefusedForm("1", "alex", listOf("Lunch")))

        requireNotNull(toasts.messages.single().onClose)()

        assertEquals(emptyList<RefusedForm>(), refused.all.value)
    }

    @Test
    fun aSavedOrWaitingChangeIsSilent() {
        offer()
        saving(ChangeResult.Saved).save(draft, SeriesScope.All)
        saving(ChangeResult.Waiting).save(draft, SeriesScope.All)

        assertEquals(0, toasts.messages.size)
    }
}

private class KeptForms : RefusedForms {
    override val all = MutableStateFlow(emptyList<RefusedForm>())

    override suspend fun drop(id: String) = all.update { forms -> forms.filterNot { it.id == id } }
}
