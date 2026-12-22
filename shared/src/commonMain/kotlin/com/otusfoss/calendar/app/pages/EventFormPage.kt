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
                saving.save(draft, series) { RefusedForm.asked = ReopenedForm(page, form) }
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
 * outlive the screen that saved, so `App` shows the form, over whichever page is open by then.
 */
private object RefusedForm {
    var asked: ReopenedForm? by mutableStateOf(null)
    private var placed: ReopenedForm? = null

    /** The page for [asked] over [open], so back returns there as it was, and the two never share state. */
    fun over(
        asked: ReopenedForm,
        open: CalendarPage,
    ): CalendarPage {
        val page = asked.page.copy(parent = open)
        placed = ReopenedForm(page, asked.values)
        return page
    }

    fun kept(page: CalendarPage.EventForm): List<String> = placed?.takeIf { it.page == page }?.values.orEmpty()

    fun opened(page: CalendarPage.EventForm) {
        if (placed?.page != page) return
        placed = null
        asked = null
    }
}

/** Shows the form a refused save asked to see again over the [open] page. */
@Composable
internal fun ReopenRefusedForm(
    open: CalendarPage,
    show: (CalendarPage) -> Unit,
) {
    val asked = RefusedForm.asked ?: return
    LaunchedEffect(asked) { show(RefusedForm.over(asked, open)) }
}
