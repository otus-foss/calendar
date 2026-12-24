package com.otusfoss.calendar.core.events.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.InvitationRepository
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.presentation.ChangeToasts

/**
 * Answers for someone else's event, from its page or from the menu of a held one, with Undo. For a
 * repeating event it first asks which of its events the answer is for, which `EventAnswerSheet` shows.
 * An invitation that is only in a mail is answered as a whole.
 */
class EventAnswering(
    private val invitations: InvitationRepository,
    private val changes: ChangeToasts,
) {
    internal var question by mutableStateOf<AnswerQuestion?>(null)
        private set

    /** Gives [answer] and keeps [event] in [calendar]. [onAnswer] runs once it goes, such as to close its page. */
    fun answer(
        event: Occurrence,
        answer: Answer,
        calendar: CalendarKey = event.calendar,
        onAnswer: () -> Unit = {},
    ) {
        val asked = AnswerQuestion(event, answer, calendar, onAnswer)
        if (event.repeats && !event.key.event.onlyInMail) question = asked else pick(SeriesScope.All, asked)
    }

    internal fun pick(
        scope: SeriesScope,
        asked: AnswerQuestion,
    ) {
        changes.answered(asked.answer) {
            invitations.answer(asked.event.key, asked.answer, asked.calendar, scope)
        }
        asked.onAnswer()
    }

    internal fun dismiss() {
        question = null
    }
}

/** An [answer] that waits to hear which events of a series it is for. */
internal data class AnswerQuestion(
    val event: Occurrence,
    val answer: Answer,
    val calendar: CalendarKey,
    val onAnswer: () -> Unit,
)
