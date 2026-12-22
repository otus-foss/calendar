package com.otusfoss.calendar.app.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.app.CalendarPage
import com.otusfoss.calendar.app.EventFormTarget
import com.otusfoss.calendar.app.PageContext
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.event.presentation.EventFormExits
import com.otusfoss.calendar.feature.event.presentation.EventFormSources
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.calendar.feature.event.presentation.EventSaving
import com.otusfoss.calendar.feature.event.presentation.screens.EventFormScreen

/** The form for a new event or for changing one. */
@Composable
internal fun EventFormPage(
    page: CalendarPage.EventForm,
    context: PageContext,
) {
    val state = rememberFormState(page, context)
    LaunchedEffect(page) { RefusedForm.opened(page) }
    EventFormScreen(state)
}

@Composable
private fun rememberFormState(
    page: CalendarPage.EventForm,
    context: PageContext,
): EventFormState {
    val services = context.states.services
    val scope = rememberCoroutineScope()
    val saving = EventSaving(services.events, services.toasts, services.work)
    val sources =
        EventFormSources(
            services.events,
            services.calendars,
            services.settings,
            DeviceClock(),
            context.states.chosenAccount,
        )
    val exits =
        EventFormExits(
            leave = { context.navigation.back(page) },
            save = { draft, series, form ->
                context.navigation.back(page)
                saving.save(draft, series) {
                    // A new event has no page to open yet, so any key of its account leads to the form.
                    val key = draft.key ?: OccurrenceKey(EventKey(draft.calendar.account, ""))
                    RefusedForm.reopening = ReopenedForm(page, form)
                    services.requests.openEvent(key)
                }
            },
        )
    val target = page.target
    val build = { restored: List<String> ->
        EventFormState(
            (target as? EventFormTarget.Change)?.key,
            (target as? EventFormTarget.New)?.start,
            sources,
            scope,
            exits,
            restored,
        )
    }
    return rememberSaveable(page, saver = listSaver(save = { it.saved() }, restore = build)) {
        build(RefusedForm.kept(page))
    }
}

private class ReopenedForm(
    val page: CalendarPage.EventForm,
    val values: List<String>,
)

/**
 * A form whose save was refused, held from its toast's action until it shows again. The action can
 * outlive the screen that saved, so it asks the app for the event's page, which opens the form.
 */
private object RefusedForm {
    var reopening: ReopenedForm? by mutableStateOf(null)

    fun kept(page: CalendarPage.EventForm): List<String> = reopening?.takeIf { it.page == page }?.values.orEmpty()

    fun opened(page: CalendarPage.EventForm) {
        if (reopening?.page == page) reopening = null
    }
}

/** Goes on to the form a refused save asked to see again. */
@Composable
internal fun ReopenRefusedForm(context: PageContext) {
    val page = RefusedForm.reopening?.page ?: return
    LaunchedEffect(page) { context.navigation.go(page) }
}
