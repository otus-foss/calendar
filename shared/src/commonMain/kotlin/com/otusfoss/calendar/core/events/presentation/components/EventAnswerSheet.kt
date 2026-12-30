package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.presentation.EventAnswering
import com.otusfoss.calendar.core.people.domain.Answer

/** What [answering] asks now. Show it once, over every page that answers. */
@Composable
fun EventAnswerSheet(answering: EventAnswering) {
    val question = answering.question ?: return
    val title =
        when (question.answer) {
            Answer.Accepted -> "Accept repeating event"
            Answer.Maybe -> "Mark repeating event as maybe"
            Answer.Declined -> "Decline repeating event"
        }
    // An invitation has no answer for "This and future events": that would split the organizer's series.
    ScopeSheet(title, { answering.pick(it, question) }, answering::dismiss, following = false)
}
