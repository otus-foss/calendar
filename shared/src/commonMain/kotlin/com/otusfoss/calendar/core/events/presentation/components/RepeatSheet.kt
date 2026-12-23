package com.otusfoss.calendar.core.events.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.presentation.formatRepeat
import com.otusfoss.calendar.core.events.presentation.formatRepeatLine
import com.otusfoss.core.dateformat.firstDayOfWeek
import com.otusfoss.core.designsystem.calendar.controls.elements.WeekdayPicker
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.shared.selection.components.SaveOnDone
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * Picks how often an event on [start] repeats. A weekly rule shows the weekdays and reads the rule
 * back under them. A new one keeps the day of [start]. One that is there keeps its own days, since
 * [start] can be a date that was moved off them. A rule the app cannot make stands first under its
 * own name and stays unless another row is picked. Done runs [onPick] when the rule changed.
 */
@Composable
fun RepeatSheet(
    repeat: Repeat,
    start: LocalDate,
    onPick: (Repeat) -> Unit,
    onDismiss: () -> Unit,
) {
    val dates = LocalDateFormatter.current
    val startDay = start.dayOfWeek
    val weekStart = remember { firstDayOfWeek() }
    val kept = repeat.weekdays
    var days by rememberSaveable(stateSaver = DaysSaver) { mutableStateOf(kept.ifEmpty { setOf(startDay) }) }
    // The start's day stays ticked unless the rule runs without it, and the last day never unticks.
    val locked = if (kept.isEmpty() || startDay in kept) startDay else days.singleOrNull()
    // The sheet picks a row, not a rule, so choosing weekdays does not replace the weekly row.
    val own = repeat.row
    ChoiceSheet(
        "Repeat",
        ChoiceOptions(RepeatRow.entries.filter { it != RepeatRow.Custom || own == it }, own),
        row = { ChoiceRow(dates.formatRepeat(it.rule(setOf(startDay), repeat))) },
        onSelect = { row ->
            val picked = row.rule(days, repeat)
            if (picked != repeat) onPick(picked)
        },
        onDismiss = onDismiss,
        saveOnDone =
            SaveOnDone(
                below = { row ->
                    // The box stays when the days fold away, so the sheet's spacing never jumps.
                    Box {
                        Collapsible(row == RepeatRow.Weekly) {
                            WeeklyDays(dates.formatRepeatLine(Repeat.Weekly(days), start)) {
                                WeekdayPicker(
                                    days,
                                    onToggle = { days = if (it in days) days - it else days + it },
                                    weekStart = weekStart,
                                    locked = locked,
                                )
                            }
                        }
                    }
                },
            ),
    )
}

/** The weekday picker under its label, and [line], the rule read back. */
@Composable
private fun WeeklyDays(
    line: String,
    picker: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
        Caption("On")
        picker()
        Caption(line)
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = Spacing.xs),
        color = OtusColors.text2,
        fontSize = SheetTokens.detailSize,
    )
}

/** The rows of the sheet; [Custom] only shows for a rule the app cannot make. */
private enum class RepeatRow { Custom, Never, Daily, Weekly, Monthly, Yearly }

private val Repeat.row: RepeatRow
    get() =
        when (this) {
            Repeat.Never -> RepeatRow.Never
            Repeat.Daily -> RepeatRow.Daily
            is Repeat.Weekly -> RepeatRow.Weekly
            Repeat.Monthly -> RepeatRow.Monthly
            Repeat.Yearly -> RepeatRow.Yearly
            is Repeat.Custom -> RepeatRow.Custom
        }

/** The weekdays a weekly rule names, also one with an end; empty for any other rule. */
private val Repeat.weekdays: Set<DayOfWeek>
    get() =
        when (this) {
            is Repeat.Weekly -> days
            is Repeat.Custom -> days
            else -> emptySet()
        }

/** The rule this row stands for, weekly on [days]; the custom row stands for [current]. */
private fun RepeatRow.rule(
    days: Set<DayOfWeek>,
    current: Repeat,
): Repeat =
    when (this) {
        RepeatRow.Custom -> current
        RepeatRow.Never -> Repeat.Never
        RepeatRow.Daily -> Repeat.Daily
        RepeatRow.Weekly -> Repeat.Weekly(days)
        RepeatRow.Monthly -> Repeat.Monthly
        RepeatRow.Yearly -> Repeat.Yearly
    }

private val DaysSaver: Saver<Set<DayOfWeek>, Any> =
    listSaver(save = { days -> days.map { it.name } }, restore = { names -> names.map(DayOfWeek::valueOf).toSet() })
