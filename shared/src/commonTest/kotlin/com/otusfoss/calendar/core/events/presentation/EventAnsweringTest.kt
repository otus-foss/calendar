package com.otusfoss.calendar.core.events.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.HeldChange
import com.otusfoss.calendar.core.sync.domain.ImpossibleChange
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class EventAnsweringTest {
    private val scopes = mutableListOf<SeriesScope?>()

    private val invitations =
        object : InvitationRepository {
            override val pending: Flow<List<Invitation>> = emptyFlow()

            override suspend fun answer(
                occurrence: OccurrenceKey,
                answer: Answer,
                calendar: CalendarKey,
                scope: SeriesScope?,
            ): HeldChange {
                scopes += scope
                return ImpossibleChange
            }
        }

    private fun TestScope.answering(): EventAnswering {
        val work = TestScope(UnconfinedTestDispatcher(testScheduler))
        return EventAnswering(invitations, ChangeToasts(ToastState(), work, MutableStateFlow(true)))
    }

    private fun repeating(event: EventKey): Occurrence {
        val day = EventTime.wholeDays(LocalDate(2026, 3, 2))
        return Occurrence(OccurrenceKey(event), ALEX_HOME, "Weekly", day, repeats = true)
    }

    @Test
    fun aSeriesInACalendarAsksWhichEventsTheAnswerIsFor() =
        runTest {
            val answering = answering()

            answering.answer(repeating(EventKey(ALEX_ACCOUNT, "e1")), Answer.Accepted)

            assertEquals(Answer.Accepted, answering.question?.answer)
            assertEquals(emptyList(), scopes)
        }

    @Test
    fun aSeriesThatIsOnlyInAMailIsAnsweredWithoutAsking() =
        runTest {
            val answering = answering()

            answering.answer(repeating(EventKey.ofInvitation(ALEX_ACCOUNT, "u1")), Answer.Accepted)

            assertEquals(null, answering.question)
            assertEquals(listOf<SeriesScope?>(SeriesScope.All), scopes)
        }
}
