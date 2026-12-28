package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.presentation.components.CalendarsTickSheet
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.dayChoices
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.shared.contacts.components.ContactRow
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.dates.components.DateRangePicker
import com.otusfoss.core.designsystem.shared.dates.components.DateShortcut
import com.otusfoss.core.designsystem.shared.overlays.components.ListSheet
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFootnote
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.selection.components.PickerSearch
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.LocalDate

/**
 * The sheet a search pill opens, as Mail's filter sheets work: picks change a draft that Done
 * applies, Clear empties it, and dismissing the sheet drops it.
 */
@Composable
internal fun SearchSheet(
    filter: SearchFilter,
    state: SearchState,
    onDismiss: () -> Unit,
) {
    when (filter) {
        SearchFilter.People -> PeopleSheet(state, onDismiss)
        SearchFilter.Date -> DaysSheet(state, onDismiss)
        SearchFilter.Calendars -> CalendarsSheet(state, onDismiss)
    }
}

@Composable
private fun PeopleSheet(
    state: SearchState,
    onDismiss: () -> Unit,
) {
    // An address is the same person however it is capitalized, so picks are kept in lower case.
    var picked by rememberSaveable { mutableStateOf(state.query.people.map { it.email.lowercase() }) }
    var text by rememberSaveable { mutableStateOf("") }
    // Picked people stay listed, so they can be unticked, also once no event has them.
    val people =
        remember(state.everyone, state.query.people) {
            (state.everyone.orEmpty() + state.query.people).distinctBy { it.email.lowercase() }
        }
    val matches =
        remember(people, text) {
            people.filter { it.label.contains(text.trim(), true) || it.email.contains(text.trim(), true) }
        }
    ListSheet(
        SearchFilter.People.title,
        onDismiss,
        done =
            UiAction("Done", onClick = {
                val chosen = people.filter { it.email.lowercase() in picked }.toSet()
                state.narrow { copy(people = chosen) }
                onDismiss()
            }),
        onClear = { picked = emptyList() },
        search = { PickerSearch(text, { text = it }, "Search people") },
        scrolls = true,
    ) {
        // Empty until everyone is read, so the list never flashes "No people yet".
        Collapsible(expanded = state.everyone != null) {
            LazyColumn(Modifier.fillMaxWidth()) {
                if (matches.isEmpty()) {
                    item { SheetFootnote(if (people.isEmpty()) "No people yet" else "No matches") }
                }
                items(matches, key = { it.email.lowercase() }) { person ->
                    val address = person.email.lowercase()
                    val on = address in picked
                    PersonRow(person, on) { picked = if (on) picked - address else picked + address }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(
    person: Person,
    picked: Boolean,
    onClick: () -> Unit,
) = ContactRow(
    person.label,
    person.email.takeIf { it != person.label },
    person.avatar,
    onClick,
    Modifier.sheetRowInset(),
    picked = picked,
)

@Composable
private fun CalendarsSheet(
    state: SearchState,
    onDismiss: () -> Unit,
) = CalendarsTickSheet(
    SearchFilter.Calendars.title,
    state.offered,
    initial = state.query.calendars,
    onDone = { chosen ->
        state.narrow { copy(calendars = chosen.toSet()) }
        onDismiss()
    },
    onDismiss = onDismiss,
)

/** Today, this week, this month, or a range of any days, in Core's range picker. */
@Composable
private fun DaysSheet(
    state: SearchState,
    onDismiss: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val today = state.clock.today()
    val asked = state.query.days
    var start by rememberSaveable { mutableStateOf(asked?.start?.toString()) }
    var end by rememberSaveable { mutableStateOf(asked?.endInclusive?.toString()) }
    ListSheet(
        SearchFilter.Date.title,
        onDismiss,
        done =
            UiAction("Done", onClick = {
                val days = start?.let { LocalDate.parse(it)..LocalDate.parse(end ?: it) }
                state.narrow { copy(days = days) }
                onDismiss()
            }),
        onClear = {
            start = null
            end = null
        },
        scrolls = true,
    ) {
        val weekStart = firstDayOfWeek(dates.localeIdentifier)
        DateRangePicker(
            start,
            end,
            dates,
            latest = LocalDate(today.year + YEARS_AHEAD, LAST_MONTH, LAST_DAY),
            shortcuts =
                dayChoices(today, weekStart).map { DateShortcut(it.label, it.days.start, it.days.endInclusive) },
            weekStart = weekStart,
        ) { first, last ->
            start = first
            end = last
        }
    }
}

/** How far ahead a range can be picked: further than anyone plans, and short enough to scroll. */
private const val YEARS_AHEAD = 5
private const val LAST_MONTH = 12
private const val LAST_DAY = 31
