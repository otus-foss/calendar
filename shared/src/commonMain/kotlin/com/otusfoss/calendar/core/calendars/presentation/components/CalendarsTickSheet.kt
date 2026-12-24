package com.otusfoss.calendar.core.calendars.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.folders.elements.FolderColorSwatch
import com.otusfoss.core.designsystem.shared.overlays.components.ListSheet
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFootnote
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.rows.elements.RowCaption
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickStyle
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes

/**
 * Ticks any number of calendars under the names of their [accounts], starting with [initial]. [done]
 * hands over the ticked ones in the order of the list. With [needsOne], it is off while none is ticked.
 * A second quick tap on Clear also runs it, then with none.
 */
@Composable
internal fun CalendarsTickSheet(
    title: String,
    accounts: List<CalendarAccount>,
    initial: Collection<CalendarKey>,
    onDone: (List<CalendarKey>) -> Unit,
    onDismiss: () -> Unit,
    done: String = "Done",
    needsOne: Boolean = false,
) {
    var ticked by rememberSaveable { mutableStateOf(initial.map { it.toString() }) }
    val chosen = accounts.calendars.map { it.key }.filter { it.toString() in ticked }
    ListSheet(
        title,
        onDismiss,
        done = UiAction(done, enabled = !needsOne || chosen.isNotEmpty()) { onDone(chosen) },
        onClear = { ticked = emptyList() },
    ) {
        if (accounts.isEmpty()) SheetFootnote("No calendars")
        accounts.forEach { account ->
            RowCaption(account.name, Modifier.sheetRowInset())
            account.calendars.forEach { calendar ->
                val key = calendar.key.toString()
                val on = key in ticked
                PickRow(
                    calendar.name,
                    null,
                    PickMark(on, multiple = true, style = PickStyle.Check),
                    { ticked = if (on) ticked - key else ticked + key },
                ) { FolderColorSwatch(FolderColor.nearest(calendar.color), size = Sizes.calendarDot) }
            }
        }
    }
}
