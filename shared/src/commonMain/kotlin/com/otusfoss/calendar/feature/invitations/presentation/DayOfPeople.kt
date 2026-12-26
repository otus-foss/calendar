package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.core.designsystem.calendar.grid.components.AvailabilityColumn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Everyone's day side by side. */
internal data class DayOfPeople(
    val day: LocalDate,
    val columns: List<AvailabilityColumn>,
    val outline: ClosedRange<LocalDateTime>?,
    val opensAt: LocalTime,
)
