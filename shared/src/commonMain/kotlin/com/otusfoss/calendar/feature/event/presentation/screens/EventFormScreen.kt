package com.otusfoss.calendar.feature.event.presentation.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.events.presentation.components.ScopeSheet
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.calendar.feature.event.presentation.EventForm
import com.otusfoss.calendar.feature.event.presentation.EventFormState
import com.otusfoss.calendar.feature.event.presentation.FormQuestion
import com.otusfoss.calendar.feature.event.presentation.components.EventFormPickers
import com.otusfoss.calendar.feature.event.presentation.components.EventFormRows
import com.otusfoss.calendar.feature.event.presentation.components.FormPick
import com.otusfoss.core.dateformat.formatLongDay
import com.otusfoss.core.designsystem.calendar.controls.elements.CalendarChip
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_error
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.actionbar.components.BarContext
import com.otusfoss.core.designsystem.shared.actionbar.components.BarNotice
import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.overlays.ActionBarTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/** A new event, or one being changed. The bar says when it is and saves it. */
@Composable
fun EventFormScreen(state: EventFormState) {
    val form = state.form
    var pick by rememberSaveable { mutableStateOf<FormPick?>(null) }
    val focus = LocalFocusManager.current
    // A sheet opened over the keyboard would have to push past it.
    val open = { picked: FormPick ->
        focus.clearFocus()
        pick = picked
    }
    ActionBarHost(
        bar = form?.let { shown -> { FormBar(state, shown) { open(FormPick.Repeat) } } },
        Modifier.fillMaxSize().belowControlPanel(),
    ) { barPadding ->
        Subpage(
            title = if (state.key == null) "New event" else "Edit event",
            onBack = state::back,
            chips =
                if (hasCalendarChip(state)) {
                    { item("calendar") { FormCalendarChip(state) { open(FormPick.Calendar) } } }
                } else {
                    null
                },
        ) {
            if (form != null) Column(Modifier.padding(barPadding)) { EventFormRows(state, form, open) }
        }
    }
    if (form != null) EventFormPickers(pick, state, form) { pick = null }
    FormQuestions(state)
}

/** Whether the form has a calendar to name, or lost its own and has others to offer. */
private fun hasCalendarChip(state: EventFormState): Boolean =
    state.calendar != null || (state.form != null && state.choices.isNotEmpty())

@Composable
private fun FormCalendarChip(
    state: EventFormState,
    onPick: () -> Unit,
) {
    val calendar = state.calendar
    val choosable = state.choices.calendars.any { it.key != calendar?.key }
    CalendarChip(
        calendar?.name ?: "None",
        FolderColor.nearest(calendar?.color),
        onClick = onPick.takeIf { choosable },
    )
}

/** The Save bar, under the reason when a repeat the form cannot make again keeps Save off. */
@Composable
private fun FormBar(
    state: EventFormState,
    form: EventForm,
    onChangeRepeat: () -> Unit,
) {
    Column {
        Collapsible(state.lacksRule) {
            BarNotice(
                Res.drawable.symbol_error,
                "This repeat can't be saved again",
                "Change repeat",
                onChangeRepeat,
                Modifier.padding(bottom = ActionBarTokens.gap),
                wraps = true,
            )
        }
        SaveBar(state, form)
    }
}

@Composable
private fun SaveBar(
    state: EventFormState,
    form: EventForm,
) {
    val day = form.first
    val times = formatTimes(form.time)
    val date = LocalDateFormatter.current.formatLongDay(day, withYear = day.year != state.today.year)
    ActionBar(
        BarAction(UiAction("Save", Res.drawable.symbol_check, enabled = state.canSave, onClick = state::save)),
        context =
            BarContext(
                times,
                BarToken.Date(day.month.name.take(MONTH_LETTERS), day.day.toString()),
                "$date, $times",
            ),
    )
}

@Composable
private fun FormQuestions(state: EventFormState) {
    when (val question = state.question) {
        null -> Unit
        is FormQuestion.Scope -> SaveScopeSheet(state, question)
        FormQuestion.Discard -> DiscardDialog(state)
    }
}

@Composable
private fun SaveScopeSheet(
    state: EventFormState,
    question: FormQuestion.Scope,
) = ScopeSheet("Save changes to", state::pickScope, state::dismiss, question.onlyThis, question.following)

@Composable
private fun DiscardDialog(state: EventFormState) {
    ConfirmDialog(
        if (state.key == null) "Discard this event?" else "Discard your changes?",
        message = null,
        confirmLabel = "Discard",
        onConfirm = state::discard,
        onDismiss = state::dismiss,
        dismissLabel = "Keep editing",
    )
}

/** As many letters of a month as the bar's date token holds. */
private const val MONTH_LETTERS = 3
