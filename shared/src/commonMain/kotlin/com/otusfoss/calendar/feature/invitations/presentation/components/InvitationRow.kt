package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.events.presentation.formatInvitationLine
import com.otusfoss.calendar.core.events.presentation.formatShortDay
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.events.presentation.symbol
import com.otusfoss.calendar.core.events.presentation.verb
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.core.designsystem.calendar.events.components.InvitationEntry
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.pages.components.pageSidePadding
import com.otusfoss.core.designsystem.shared.rows.components.EntryNeighbors
import com.otusfoss.core.designsystem.shared.swipe.components.SwipeAction
import com.otusfoss.core.designsystem.shared.swipe.components.SwipeActions
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate

/**
 * One invitation of the list: swiped right it is accepted, swiped left declined, and held it offers
 * all three answers.
 */
@Composable
internal fun InvitationRow(
    invitation: Invitation,
    today: LocalDate,
    neighbors: EntryNeighbors,
    onOpen: () -> Unit,
    onAnswer: (Answer) -> Unit,
) {
    val formatter = LocalDateFormatter.current
    val time = invitation.event.occurrence.time
    val answers = Answer.entries.associateWith { UiAction(it.verb, it.symbol) { onAnswer(it) } }
    SwipeActions(
        startToEnd = SwipeAction(answers.getValue(Answer.Accepted), dismisses = true),
        endToStart = SwipeAction(answers.getValue(Answer.Declined), dismisses = true),
        // The swipe insets the card itself, as the list is as wide as the screen.
        edgeInset = pageSidePadding(),
    ) {
        HoldMenu(answers.values.toList()) { onHold ->
            InvitationEntry(
                title = invitation.event.occurrence.shownTitle,
                line = formatter.formatInvitationLine(invitation.organizer, time),
                date = formatter.formatShortDay(time.start.date, withYear = time.start.year != today.year),
                avatar = invitation.organizer.avatar,
                onClick = onOpen,
                neighbors = neighbors,
                onLongClick = onHold,
            )
        }
    }
}
