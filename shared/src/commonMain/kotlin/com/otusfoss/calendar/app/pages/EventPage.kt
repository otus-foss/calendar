package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.EventFormTarget
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.app.eventActions
import com.otusfoss.calendar.feature.event.presentation.EventScreenActions
import com.otusfoss.calendar.feature.event.presentation.EventState
import com.otusfoss.calendar.feature.event.presentation.screens.EventScreen

/**
 * The page of one occurrence, or its invitation while it waits for the user's answer. It closes when
 * its event is deleted elsewhere while the page is open.
 */
@Composable
internal fun EventPage(
    page: CalendarPage.Event,
    context: PageContext,
) {
    val services = context.states.services
    val scope = rememberCoroutineScope()
    val build = { restored: List<String> ->
        EventState(page.key, services.events, services.calendars, scope, services.changes, restored)
    }
    val state = rememberSaveable(page, saver = listSaver(save = { it.saved() }, restore = build)) { build(emptyList()) }
    CloseWhenGone(page, state, context)
    // An answer given here leaves the page, which stays the invitation while it slides away.
    var leaving by remember(page) { mutableStateOf(false) }
    if (leaving || state.details?.occurrence?.awaitsAnswer == true) {
        InvitationOfEvent(page, context) { leaving = true }
    } else {
        EventScreen(state, eventScreenActions(page, context), answerBar(state.details, context))
    }
}

/** Saved, so an event deleted while the process was gone closes its page too. */
@Composable
private fun CloseWhenGone(
    page: CalendarPage.Event,
    state: EventState,
    context: PageContext,
) {
    var wasThere by rememberSaveable(page) { mutableStateOf(false) }
    LaunchedEffect(state.present) {
        if (state.present == true) wasThere = true
        if (state.present == false && wasThere) context.navigation.back(page)
    }
}

@Composable
private fun eventScreenActions(
    page: CalendarPage.Event,
    context: PageContext,
): EventScreenActions {
    val held = context.eventActions(page)
    val navigation = context.navigation
    val back = { navigation.back(page) }
    return EventScreenActions(
        back = back,
        edit = { navigation.go(CalendarPage.EventForm(EventFormTarget.Change(page.key), parent = page)) },
        invite = { navigation.go(CalendarPage.InvitePeople(page.key, parent = page)) },
        delete = { context.states.deletion.delete(it, back) },
        open = { navigation.go(CalendarPage.Event(it.key, parent = page)) },
        held = held::of,
    )
}
