package com.otusfoss.calendar.feature.schedule.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth

/**
 * What the user picked on the Schedule, which lasts while the page does. The view is not here: it is
 * a setting of the device.
 */
data class ScheduleSelection(
    /** The selected day; null for today, which then follows the date. */
    val day: LocalDate? = null,
    /** A month browsed to; null for the selected day's. */
    val month: YearMonth? = null,
    /** Whether the Month view lists the selected day although it is today, because the user tapped it. */
    val listsDay: Boolean = false,
) {
    companion object {
        val Saver: Saver<ScheduleSelection, Any> =
            listSaver(
                save = { listOf(it.day?.toString().orEmpty(), it.month?.toString().orEmpty(), it.listsDay.toString()) },
                restore = { (day, month, listsDay) ->
                    ScheduleSelection(
                        day.ifEmpty { null }?.let(LocalDate::parse),
                        month.ifEmpty { null }?.let(YearMonth::parse),
                        listsDay.toBoolean(),
                    )
                },
            )
    }
}
