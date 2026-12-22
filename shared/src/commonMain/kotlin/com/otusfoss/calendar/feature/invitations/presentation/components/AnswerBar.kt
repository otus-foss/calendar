package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction

/**
 * The bar of someone else's event on its page, with the answer given marked. Another answer applies
 * at once, with Undo, and the page stays.
 */
@Composable
fun EventAnswerBar(
    details: EventDetails,
    sources: InvitationSources,
) {
    val given = details.people.firstOrNull { it.me }?.answer
    val event = details.occurrence
    AnswerBar(given, onAnswer = { answer ->
        if (answer == given) return@AnswerBar
        sources.changes.answered(answer) { sources.invitations.answer(event.key.event, answer, event.calendar) }
    })
}

/** Decline and Maybe as words beside Accept. The bar marks the [answer] already given. */
@Composable
internal fun AnswerBar(
    answer: Answer?,
    onAnswer: (Answer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val word = { offered: Answer ->
        val label = if (offered == Answer.Declined) offered.label(answer, "Decline", "Declined") else "Maybe"
        BarAction(UiAction(label) { onAnswer(offered) }, on = answer?.let { it == offered })
    }
    val accept = Answer.Accepted.label(answer, "Accept", "Accepted")
    ActionBar(
        primary =
            BarAction(
                UiAction(accept, Res.drawable.symbol_check) { onAnswer(Answer.Accepted) },
                on = answer?.let { it == Answer.Accepted },
            ),
        modifier = modifier,
        secondary = listOf(word(Answer.Declined), word(Answer.Maybe)),
    )
}

/** [done] once this is the answer [given], else [offer]. */
private fun Answer.label(
    given: Answer?,
    offer: String,
    done: String,
): String = if (given == this) done else offer
