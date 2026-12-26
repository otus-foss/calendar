package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class LateRefusalToastsTest {
    private val shown = MutableStateFlow(true)
    private val later = MutableSharedFlow<List<RefusedChange>>()

    private fun TestScope.toasts() =
        ChangeToasts(ToastState(), TestScope(UnconfinedTestDispatcher(testScheduler)), shown, later)

    private fun ChangeToasts.texts() = toasts.messages.map { it.text }

    @Test
    fun refusalsOfOneKindCountUp() =
        runTest {
            val changes = toasts()

            later.emit(listOf(RefusedChange.SaveEvent, RefusedChange.SaveEvent))
            later.emit(listOf(RefusedChange.SendAnswer))
            changes.submit(Refusal.SaveEvent) { ChangeResult.Refused }

            assertEquals(listOf("Couldn't send your answer", "Couldn't save 3 events"), changes.texts().takeLast(2))
        }

    @Test
    fun aRefusalOffScreenWaitsForTheAppToComeBack() =
        runTest {
            shown.value = false
            val changes = toasts()
            assertEquals(0, later.subscriptionCount.value, "nothing is taken while nobody looks")

            shown.value = true
            later.emit(listOf(RefusedChange.DeleteEvent))

            assertEquals(listOf("Couldn't delete the event"), changes.texts())
        }
}
