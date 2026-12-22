package com.otusfoss.calendar.feature.calendars

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar

/** Calendars beyond the two accounts of the designs, for the pictures of crowded and long content. */
object CalendarVariants {
    private val colors = listOf("#3d6fe3", "#07837f", "#c45205", "tomato", "gold", "#5f3dc4", "hotpink", null)

    /** Three accounts with 25 calendars between them. */
    val crowded =
        listOf("Studio" to 11, "Home" to 9, "Club" to 5).map { (name, count) ->
            account(name, (1..count).map { "$name calendar $it" })
        }

    val longNames =
        listOf(
            account(
                "Studio for exhibitions and printed matter",
                listOf("Gallery openings, fairs, and everything the studio lends out", "Work"),
            ),
            account("Home", listOf("Personal")),
        )

    private fun account(
        name: String,
        calendars: List<String>,
    ): CalendarAccount {
        val key = AccountKey("alex@${name.substringBefore(' ').lowercase()}.test", name)
        return CalendarAccount(
            key,
            name,
            listOf(key.loginId),
            calendars.mapIndexed { index, calendar ->
                UserCalendar(CalendarKey(key, calendar), calendar, colors[index % colors.size])
            },
            mayCreateCalendar = true,
        )
    }
}

/** [content] at twice the system's text size. */
@Composable
internal fun LargeText(content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f), content = content)
}
