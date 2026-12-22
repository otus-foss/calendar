package com.otusfoss.calendar.feature.search.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.search.presentation.SearchState
import com.otusfoss.calendar.feature.search.presentation.formatSearchDays
import com.otusfoss.core.avatar.ui.presentation.toChipAvatarOr
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_calendar_add_on
import com.otusfoss.core.designsystem.resources.symbol_calendar_month
import com.otusfoss.core.designsystem.resources.symbol_person
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.people.components.AvatarStackChip
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.controls.ControlTokens
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter

/** What a search can be narrowed by, in the order of its pills, named as its sheet is. */
enum class SearchFilter(
    val title: String,
) {
    People("People"),
    Date("Date"),
    Calendars("Calendars"),
}

/** The pill of [filter], which names what is picked once something is. */
@Composable
internal fun SearchPill(
    filter: SearchFilter,
    state: SearchState,
    onClick: () -> Unit,
) {
    when (filter) {
        SearchFilter.People -> PeoplePill(state.query.people.toList(), onClick)
        SearchFilter.Date -> DatePill(state, onClick)
        SearchFilter.Calendars -> CalendarsPill(picked(state), onClick)
    }
}

internal val Person.avatar: ChipAvatar get() = null.toChipAvatarOr(name.orEmpty(), email)

/** The picked calendars, looked up among all of them, so a pick that no longer shows is still named. */
private fun picked(state: SearchState): List<UserCalendar> =
    state.accounts.calendars.filter { it.key in state.query.calendars }

/** One person shows their avatar and first name; more show overlapping avatars, as Mail's From pill. */
@Composable
private fun PeoplePill(
    people: List<Person>,
    onClick: () -> Unit,
) {
    if (people.isEmpty()) {
        Chip(SearchFilter.People.title, onClick) { Symbol(Res.drawable.symbol_person) }
        return
    }
    val hidden = people.size - ControlTokens.CHIP_AVATAR_LIMIT
    val first =
        people
            .singleOrNull()
            ?.label
            ?.substringBefore(' ')
            ?.substringBefore('@')
    AvatarStackChip(
        people.map { it.avatar },
        first ?: "+$hidden".takeIf { hidden > 0 },
        "People: ${people.joinToString { it.label }}",
        onClick,
    )
}

@Composable
private fun DatePill(
    state: SearchState,
    onClick: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val days = state.query.days
    val label =
        days?.let { dates.formatSearchDays(it, state.clock.today(), firstDayOfWeek(dates.localeIdentifier)) }
    Chip(label ?: SearchFilter.Date.title, onClick, selected = days != null) {
        Symbol(Res.drawable.symbol_calendar_add_on)
    }
}

@Composable
private fun CalendarsPill(
    picked: List<UserCalendar>,
    onClick: () -> Unit,
) {
    val single = picked.singleOrNull()
    val label = single?.name ?: "Calendars".let { if (picked.isEmpty()) it else "$it · ${picked.size}" }
    Chip(label, onClick, selected = picked.isNotEmpty()) {
        if (single == null) {
            Symbol(Res.drawable.symbol_calendar_month)
        } else {
            FolderColorSwatch(FolderColor.nearest(single.color), size = Sizes.calendarDot)
        }
    }
}
