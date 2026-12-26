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
import com.otusfoss.calendar.app.readPage
import com.otusfoss.calendar.app.saved
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.feature.event.presentation.EventFormExits
import com.otusfoss.calendar.feature.event.presentation.EventFormSources
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.calendar.feature.event.presentation.screens.EventFormScreen

/** The form for a new event or for changing one. */
@Composable
internal fun EventFormPage(
    page: CalendarPage.EventForm,
    context: PageContext,
) {
    val state = rememberFormState(page, context)
    LaunchedEffect(page) { RefusedFormPage.opened(page) }
    EventFormScreen(state)
}

@Composable
private fun rememberFormState(
    page: CalendarPage.EventForm,
    context: PageContext,
): EventFormState {
    val services = context.states.services
    val scope = rememberCoroutineScope()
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
                services.eventSaving.save(draft.copy(form = ReopenedForm(page, form).saved()), series)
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
        build(RefusedFormPage.kept(page))
    }
}

private class ReopenedForm(
    val page: CalendarPage.EventForm,
    val values: List<String>,
) {
    fun saved(): List<String> = page.copy(parent = CalendarPage.Schedule).saved() + values
}

/** Reads what [ReopenedForm.saved] wrote; null when it is not a form. */
private fun List<String>.readForm(): ReopenedForm? {
    val text = iterator()
    val page = text.readPage() as? CalendarPage.EventForm ?: return null
    return ReopenedForm(page, text.asSequence().toList())
}

/**
 * A form whose save was refused, held from its toast's action until it shows again. The action can
 * outlive the screen that saved, so `App` shows the form, over whichever page is open by then.
 */
internal object RefusedFormPage {
    private var asked: ReopenedForm? by mutableStateOf(null)
    private var placed: ReopenedForm? = null

    /** Asks for the form that a refused event was saved with, as [text]. */
    fun ask(text: List<String>) {
        asked = text.readForm()
    }

    /** Runs [show] with the page of the form asked for, over the [open] one. */
    @Composable
    fun Reopen(
        open: CalendarPage,
        show: (CalendarPage) -> Unit,
    ) {
        val form = asked ?: return
        LaunchedEffect(form) { show(over(form, open)) }
    }

    /** The page for [asked] over [open], so back returns there as it was, and the two never share state. */
    private fun over(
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
