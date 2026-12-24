package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.dayChoices
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.dates.components.DateRangePicker
import com.otusfoss.core.designsystem.shared.dates.components.DateShortcut
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.overlays.components.ListSheet
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFootnote
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.rows.elements.SectionCaption
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.shared.selection.components.PickerSearch
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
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
    var picked by rememberSaveable { mutableStateOf(state.query.people.map { it.email }) }
    var text by rememberSaveable { mutableStateOf("") }
    // Picked people stay listed, so they can be unticked, also once no event has them.
    val people = (state.everyone + state.query.people).distinctBy { it.email.lowercase() }
    val matches = people.filter { it.label.contains(text.trim(), true) || it.email.contains(text.trim(), true) }
    ListSheet(
        SearchFilter.People.title,
        onDismiss,
        done =
            UiAction("Done", onClick = {
                val chosen = people.filter { it.email in picked }.toSet()
                state.narrow { copy(people = chosen) }
                onDismiss()
            }),
        onClear = { picked = emptyList() },
        search = { PickerSearch(text, { text = it }, "Search people…") },
    ) {
        if (matches.isEmpty()) SheetFootnote(if (people.isEmpty()) "No people yet" else "No matches")
        matches.forEach { person ->
            val on = person.email in picked
            PickRow(
                person.label,
                person.email.takeIf { it != person.label },
                PickMark(on, multiple = true, style = PickStyle.Check),
                { picked = if (on) picked - person.email else picked + person.email },
            ) { PersonAvatar(person.avatar, AvatarTokens.size) }
        }
    }
}

@Composable
private fun CalendarsSheet(
    state: SearchState,
    onDismiss: () -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(state.query.calendars.map { it.toString() }) }
    ListSheet(
        SearchFilter.Calendars.title,
        onDismiss,
        done =
            UiAction("Done", onClick = {
                val chosen =
                    state.offered.calendars
                        .map { it.key }
                        .filter { it.toString() in picked }
                        .toSet()
                state.narrow { copy(calendars = chosen) }
                onDismiss()
            }),
        onClear = { picked = emptyList() },
    ) {
        if (state.offered.isEmpty()) SheetFootnote("No calendars")
        state.offered.forEach { account ->
            SectionCaption(account.name, Modifier.sheetRowInset())
            account.calendars.forEach { calendar ->
                val key = calendar.key.toString()
                val on = key in picked
                PickRow(
                    calendar.name,
                    null,
                    PickMark(on, multiple = true, style = PickStyle.Check),
                    { picked = if (on) picked - key else picked + key },
                ) { FolderColorSwatch(FolderColor.nearest(calendar.color), size = Sizes.calendarDot) }
            }
        }
    }
}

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
        DateRangePicker(
            start,
            end,
            dates,
            latest = LocalDate(today.year + YEARS_AHEAD, LAST_MONTH, LAST_DAY),
            shortcuts =
                dayChoices(today, firstDayOfWeek(dates.localeIdentifier))
                    .map { DateShortcut(it.label, it.days.start, it.days.endInclusive) },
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
