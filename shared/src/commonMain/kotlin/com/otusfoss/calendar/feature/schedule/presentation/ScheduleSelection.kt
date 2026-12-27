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
    /** Whether [day] was still to come when picked, so it gives way to today once the date reaches it. */
    val ahead: Boolean = false,
) {
    /** A day picked ahead gives way to today once the date reaches it, as a picked today does. */
    internal fun followingToday(today: LocalDate): ScheduleSelection {
        val reached = day != null && (day == today || (ahead && day < today))
        return if (reached) copy(day = null, ahead = false) else this
    }

    companion object {
        val Saver: Saver<ScheduleSelection, Any> =
            listSaver(
                save = {
                    listOf(it.day?.toString(), it.month?.toString(), it.listsDay.toString(), it.ahead.toString())
                        .map(String?::orEmpty)
                },
                restore = { saved ->
                    val (day, month, listsDay) = saved
                    ScheduleSelection(
                        day.ifEmpty { null }?.let(LocalDate::parse),
                        month.ifEmpty { null }?.let(YearMonth::parse),
                        listsDay.toBoolean(),
                        saved.last().toBoolean(),
                    )
                },
            )
    }
}
