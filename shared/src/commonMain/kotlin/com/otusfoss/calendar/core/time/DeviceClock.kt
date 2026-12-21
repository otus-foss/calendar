package com.otusfoss.calendar.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** The device's [clock] in its current [zone], so tests can stop one and move the other. */
class DeviceClock(
    val clock: Clock = Clock.System,
    val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    fun now(): LocalDateTime = clock.now().toLocalDateTime(zone())

    fun today(): LocalDate = now().date
}
