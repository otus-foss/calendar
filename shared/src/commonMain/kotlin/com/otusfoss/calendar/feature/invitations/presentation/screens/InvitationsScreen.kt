package com.otusfoss.calendar.feature.invitations.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.sync.presentation.announced
import com.otusfoss.calendar.core.sync.presentation.notice
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.domain.answerCalendar
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.components.InvitationRow
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_mail
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.pages.components.acrossPageInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The invitations waiting for an answer, those of every account, the soonest first. */
@Composable
fun InvitationsScreen(
    sources: InvitationSources,
    sync: CalendarSync,
    onOpen: (OccurrenceKey) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = remember { DeviceClock().today() },
) {
    val invitations by remember(sources) { sources.invitations.pending }.collectAsState(null)
    val accounts by sources.calendars.accounts.collectAsState()
    val status by sync.status.collectAsState()
    val scope = rememberCoroutineScope()
    val answer = { invitation: Invitation, answer: Answer ->
        val event = invitation.event.occurrence
        val calendar = answerCalendar(event, accounts.orEmpty())
        sources.changes.answered(answer) { sources.invitations.answer(event.key, answer, calendar) }
    }
    Box(Modifier.fillMaxSize()) {
        Subpage("Invitations", onBack) {
            val pending = invitations ?: return@Subpage
            val problem = status.problem
            if (problem != null && pending.isNotEmpty()) Box(Modifier.announced()) { PageNote(problem.notice) }
            InvitationList(pending, today, onOpen = { onOpen(it.id) }, onAnswer = answer)
        }
        AnimatedVisibility(
            invitations?.isEmpty() == true,
            enter = fadeIn(motionTween()),
            exit = fadeOut(motionTween()),
            label = "No invitations",
        ) { NoInvitations(status) { scope.launch { sync.refresh() } } }
    }
}

/** Keeps the rows that just left in their places, so they fold away, and Undo unfolds them there. */
@Composable
private fun InvitationList(
    pending: List<Invitation>,
    today: LocalDate,
    onOpen: (Invitation) -> Unit,
    onAnswer: (Invitation, Answer) -> Unit,
) {
    val seen = remember { LinkedHashMap<OccurrenceKey, Invitation>() }
    val present = remember(pending) { pending.map { it.id } }
    val drawn =
        remember(pending) {
            seen.putAll(pending.associateBy { it.id })
            seen.values.sortedBy { it.event.occurrence.time.start }
        }
    // As wide as the screen, so the band behind a swiped row shows no corner beside it.
    Column(Modifier.acrossPageInset()) {
        drawn.forEach { invitation ->
            key(invitation.id) {
                Collapsible(invitation.id in present) {
                    Box(Modifier.padding(bottom = EntryTokens.gap)) {
                        InvitationRow(
                            invitation,
                            today,
                            onOpen = { onOpen(invitation) },
                            onAnswer = { onAnswer(invitation, it) },
                        )
                    }
                }
            }
        }
    }
}

private val Invitation.id: OccurrenceKey get() = event.occurrence.key

/** Why there is nothing to answer: there is nothing, or the first sync has not brought it yet. */
@Composable
private fun NoInvitations(
    sync: SyncStatus,
    onRetry: () -> Unit,
) {
    val problem = sync.problem
    when {
        // A login that has yet to sync may hold invitations, so the list is not known to be empty.
        problem != null && !sync.complete -> LoadFailure(problem, onRetry)

        sync.loaded -> EmptyState("No invitations", null, Res.drawable.symbol_mail)

        sync.running -> EmptyState("Loading invitations", null, Res.drawable.symbol_mail)

        else -> EmptyState("No invitations", null, Res.drawable.symbol_mail)
    }
}

@Composable
private fun LoadFailure(
    problem: SyncProblem,
    onRetry: () -> Unit,
) {
    EmptyState("Couldn't load invitations", problem.notice, Res.drawable.symbol_mail, "Try again", onRetry)
}
