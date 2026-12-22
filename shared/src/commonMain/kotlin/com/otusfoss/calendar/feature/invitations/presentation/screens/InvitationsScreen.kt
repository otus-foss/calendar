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
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.Invitation
import com.otusfoss.calendar.core.people.domain.Answer
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.core.sync.domain.SyncStatus
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.invitations.domain.answerCalendar
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.components.InvitationRow
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_mail
import com.otusfoss.core.designsystem.shared.feedback.components.EmptyState
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.components.entryNeighbors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The invitations waiting for an answer, those of every account, the soonest first. */
@Composable
fun InvitationsScreen(
    sources: InvitationSources,
    sync: CalendarSync,
    onOpen: (EventKey) -> Unit,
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
        sources.changes.answered(answer) { sources.invitations.answer(event.key.event, answer, calendar) }
    }
    Box(Modifier.fillMaxSize()) {
        Subpage("Invitations", onBack) {
            val pending = invitations ?: return@Subpage
            val problem = status.problem
            if (problem != null && pending.isNotEmpty()) PageNote(problem.said)
            InvitationList(pending, today, onOpen = { onOpen(it.event.occurrence.key.event) }, onAnswer = answer)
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
    val seen = remember { LinkedHashMap<Any, Invitation>() }
    val present = remember(pending) { pending.map { it.id } }
    val drawn =
        remember(pending) {
            seen.putAll(pending.associateBy { it.id })
            seen.values.sortedBy { it.event.occurrence.time.start }
        }
    Column {
        drawn.forEach { invitation ->
            key(invitation.id) {
                Collapsible(invitation.id in present) {
                    Box(Modifier.padding(bottom = EntryTokens.gap)) {
                        InvitationRow(
                            invitation,
                            today,
                            entryNeighbors(present.indexOf(invitation.id), present.size),
                            onOpen = { onOpen(invitation) },
                            onAnswer = { onAnswer(invitation, it) },
                        )
                    }
                }
            }
        }
    }
}

private val Invitation.id: Any get() = event.occurrence.key.event

/** Why there is nothing to answer: there is nothing, or the first sync has not brought it yet. */
@Composable
private fun NoInvitations(
    sync: SyncStatus,
    onRetry: () -> Unit,
) {
    val problem = sync.problem
    when {
        sync.loaded -> EmptyState("No invitations", null, Res.drawable.symbol_mail)
        problem != null -> LoadFailure(problem, onRetry)
        sync.running -> EmptyState("Loading invitations", null, Res.drawable.symbol_mail)
        else -> EmptyState("No invitations", null, Res.drawable.symbol_mail)
    }
}

@Composable
private fun LoadFailure(
    problem: SyncProblem,
    onRetry: () -> Unit,
) {
    EmptyState("Couldn’t load invitations", problem.said, Res.drawable.symbol_mail, "Try again", onRetry)
}

private val SyncProblem.said: String
    get() =
        when (this) {
            SyncProblem.Offline -> "Couldn’t reach the server."
            SyncProblem.SignIn -> "The server rejected the sign-in. Reconnect in Settings."
            SyncProblem.Server -> "The server returned an error."
        }
