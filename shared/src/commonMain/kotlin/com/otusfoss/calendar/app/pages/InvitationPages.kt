package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.eventActions
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.feature.invitations.presentation.InvitationSources
import com.otusfoss.calendar.feature.invitations.presentation.components.EventAnswerBar
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitationOfEventScreen
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitationScreen
import com.otusfoss.calendar.feature.invitations.presentation.screens.InvitationsScreen

/** The invitations waiting for an answer. */
@Composable
internal fun InvitationsPage(context: PageContext) {
    InvitationsScreen(
        rememberInvitationSources(context),
        context.states.services.sync,
        onOpen = { context.navigation.go(CalendarPage.Invitation(it)) },
        onBack = { context.navigation.back(CalendarPage.Invitations) },
    )
}

/** One invitation of the list. */
@Composable
internal fun InvitationPage(
    page: CalendarPage.Invitation,
    context: PageContext,
) {
    InvitationScreen(
        page.key,
        rememberInvitationSources(context),
        onOpenClash = { context.navigation.go(CalendarPage.Event(it.key, parent = page)) },
        clashActions = context.eventActions(page)::of,
        onBack = { context.navigation.back(page) },
    )
}

/** What the event page shows while the event still waits for the user's answer. */
@Composable
internal fun InvitationOfEvent(
    page: CalendarPage.Event,
    context: PageContext,
    onLeave: () -> Unit,
) {
    InvitationOfEventScreen(
        page.key,
        rememberInvitationSources(context),
        onOpenClash = { context.navigation.go(CalendarPage.Event(it.key, parent = page)) },
        clashActions = context.eventActions(page)::of,
        onBack = {
            onLeave()
            context.navigation.back(page)
        },
    )
}

/** The bar of the event page on someone else's event that the user may answer; null on any other. */
@Composable
internal fun answerBar(
    details: EventDetails?,
    context: PageContext,
): (@Composable () -> Unit)? {
    val access = details?.occurrence?.access
    if (access == null || access.edit || !access.answer) return null
    val sources = rememberInvitationSources(context)
    return { EventAnswerBar(details, sources) }
}

@Composable
private fun rememberInvitationSources(context: PageContext): InvitationSources =
    remember(context) {
        with(context.states.services) { InvitationSources(invitations, events, calendars, changes) }
    }
