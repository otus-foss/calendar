package com.otusfoss.calendar.core.calendars.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * Picks a calendar that takes events, each behind a dot of its color. Rows of the same name say
 * whose they are. Pass one of the [accounts] alone to move an event within it. Done runs [onPick]
 * when another calendar than [selected] was chosen.
 */
@Composable
fun CalendarPickSheet(
    title: String,
    accounts: List<CalendarAccount>,
    selected: CalendarKey?,
    onPick: (CalendarKey) -> Unit,
    onDismiss: () -> Unit,
) {
    val offered = accounts.map { found -> found.copy(calendars = found.calendars.filter { it.access.editEvents }) }
    val writable = offered.calendars
    val owners = offered.twinOwners()
    ChoiceSheet(
        title,
        ChoiceOptions(writable.map { it.key }, selected),
        row = { key ->
            val calendar = writable.first { it.key == key }
            ChoiceRow(calendar.name, detail = owners[key], swatch = FolderColor.nearest(calendar.color))
        },
        onSelect = { picked -> if (picked != null && picked != selected) onPick(picked) },
        onDismiss = onDismiss,
        saveOnDone = SaveOnDone(),
    )
}

/**
 * Whose each calendar is whose name another one here has too: its account's name, or the account's
 * address while another account with such a calendar is called the same.
 */
internal fun List<CalendarAccount>.twinOwners(): Map<CalendarKey, String> =
    flatMap { account -> account.calendars.map { account to it } }
        .groupBy { (_, calendar) -> calendar.name }
        .values
        .filter { it.size > 1 }
        .flatMap { twins ->
            twins.map { (account, calendar) ->
                val namesake = twins.any { (other, _) -> other.key != account.key && other.name == account.name }
                calendar.key to (account.addresses.firstOrNull().takeIf { namesake } ?: account.name)
            }
        }.toMap()
