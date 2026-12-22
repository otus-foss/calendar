package com.otusfoss.calendar.feature.event.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.EventDetails
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.components.ReminderSheet
import com.otusfoss.calendar.core.events.presentation.components.RepeatSheet
import com.otusfoss.calendar.core.events.presentation.components.ScopeSheet
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.feature.event.presentation.EventState
import com.otusfoss.calendar.feature.event.presentation.components.AlsoAtThisTime
import com.otusfoss.calendar.feature.event.presentation.components.EventDetailRows
import com.otusfoss.calendar.feature.event.presentation.components.OtherEvents
import com.otusfoss.calendar.feature.event.presentation.components.PeopleList
import com.otusfoss.core.designsystem.calendar.controls.elements.CalendarChip
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.resources.symbol_person_add
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing

/** Where the event page leads, and what its events offer. */
class EventScreenActions(
    val back: () -> Unit,
    val edit: () -> Unit,
    val invite: () -> Unit,
    val delete: (Occurrence) -> Unit,
    val open: (Occurrence) -> Unit,
    val held: (Occurrence) -> List<UiAction> = { emptyList() },
)

/**
 * One occurrence: its rows, what else happens then, and who takes part. The bar shows only for an
 * event the user can change.
 */
@Composable
fun EventScreen(
    state: EventState,
    actions: EventScreenActions,
) {
    val details = state.details
    val editable = details?.takeIf { it.occurrence.access.edit }
    ActionBarHost(
        bar = editable?.let { shown -> { EventBar(shown.occurrence, actions) } },
        Modifier.fillMaxSize().belowControlPanel(),
    ) { barPadding ->
        Subpage(
            // A page whose event never turned up still says what it is.
            title = details?.occurrence?.shownTitle ?: if (state.present == false) "Event" else "",
            onBack = actions.back,
            chips = state.calendar?.let { calendar -> { item("calendar") { EventChip(calendar) } } },
        ) {
            if (details != null) {
                Column(Modifier.padding(barPadding), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                    EventBody(state, details, actions)
                }
            }
        }
    }
    // The rule belongs to the series, and the server keeps no reminder for one occurrence.
    state.asking?.let { change ->
        ScopeSheet("Save changes to", { state.pickScope(change, it) }, state::dismissScope, onlyThis = false)
    }
}

@Composable
private fun EventBody(
    state: EventState,
    details: EventDetails,
    actions: EventScreenActions,
) {
    var sheet by rememberSaveable { mutableStateOf<EventSheet?>(null) }
    val editable = details.occurrence.access.edit
    EventDetailRows(
        details,
        onRepeat = if (editable) ({ sheet = EventSheet.Repeat }) else null,
        onReminder = if (editable) ({ sheet = EventSheet.Reminder }) else null,
    )
    AlsoAtThisTime(state.clashes, OtherEvents(state::calendarOf, actions.open, actions.held))
    // The user's own entry as organizer says nothing; without it an event without guests lists nobody.
    PeopleList(details.people.filterNot { it.me && it.organizer })
    val close = { sheet = null }
    when (sheet) {
        EventSheet.Repeat -> RepeatSheet(details.repeat, details.occurrence.time.start.date, state::setRepeat, close)
        EventSheet.Reminder -> ReminderSheet(details.reminders, state::setReminders, close)
        null -> Unit
    }
}

@Composable
private fun EventChip(calendar: UserCalendar) = CalendarChip(calendar.name, FolderColor.nearest(calendar.color))

@Composable
private fun EventBar(
    event: Occurrence,
    actions: EventScreenActions,
) {
    ActionBar(
        BarAction(UiAction("Edit", Res.drawable.symbol_edit, onClick = actions.edit)),
        secondary =
            listOf(
                BarAction(UiAction("Delete", Res.drawable.symbol_delete) { actions.delete(event) }),
                BarAction(UiAction("Invite people", Res.drawable.symbol_person_add, onClick = actions.invite)),
            ),
    )
}

private enum class EventSheet { Repeat, Reminder }
