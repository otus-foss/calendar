package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.time.DeviceClock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock
import kotlin.time.Instant

/** The two accounts of the Figma designs: Studio with Work and Gallery, and Home with Personal. */
object SampleCalendars {
    val studio = AccountKey("alex@studio.test", "studio")
    val home = AccountKey("alex@home.test", "home")

    val work = UserCalendar(CalendarKey(studio, "work"), "Work", "#3d6fe3", accountDefault = true)
    val gallery = UserCalendar(CalendarKey(studio, "gallery"), "Gallery", "#07837f")
    val personal = UserCalendar(CalendarKey(home, "personal"), "Personal", "#c45205", accountDefault = true)

    val accounts =
        listOf(
            CalendarAccount(studio, "Studio", listOf("alex@studio.test"), listOf(work, gallery)),
            CalendarAccount(home, "Home", listOf("alex@home.test"), listOf(personal)),
        ).map { it.copy(mayCreateCalendar = true) }

    /** Wednesday, 14 October 2026, at 13:40, between lunch and the poster review. */
    val now = LocalDateTime(2026, 10, 14, 13, 40)

    /** A device clock that stands still at [now] in Zurich. */
    val clock: DeviceClock =
        TimeZone.of("Europe/Zurich").let { zone ->
            DeviceClock(
                object : Clock {
                    override fun now(): Instant = SampleCalendars.now.toInstant(zone)
                },
            ) { zone }
        }
}
