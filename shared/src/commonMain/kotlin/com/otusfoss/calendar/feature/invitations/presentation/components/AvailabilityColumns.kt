package com.otusfoss.calendar.feature.invitations.presentation.components

import com.otusfoss.calendar.core.events.domain.EventTime
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.formatTimes
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.feature.invitations.presentation.Names
import com.otusfoss.core.designsystem.calendar.grid.components.AvailabilityColumn
import com.otusfoss.core.designsystem.calendar.grid.components.GridBlock
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import kotlinx.datetime.LocalDate

/**
 * The user's column with their events of [day] by name, then one per person that only says "Busy".
 * A person whose times are unknown has an empty column.
 */
internal fun availabilityColumns(
    day: LocalDate,
    own: List<Occurrence>,
    people: List<Person>,
    known: Map<Person, Availability>,
    names: Names,
): List<AvailabilityColumn> {
    val mine = own.filter { day in it.time.days }.map { it.block() }
    val theirs =
        people.map { person ->
            val times = (known[person] as? Availability.Known)?.times.orEmpty()
            val name = names.of(person)
            AvailabilityColumn(name, times.filter { day in it.days }.map { it.busyBlock(name) })
        }
    return listOf(AvailabilityColumn("You", mine)) + theirs
}

private fun Occurrence.block(): GridBlock =
    GridBlock(
        id = "${key.event.id}/${key.recurrenceId.orEmpty()}",
        title = shownTitle,
        place = place,
        color = FolderColor.nearest(color),
        start = time.start,
        end = time.end,
        description = "$shownTitle, ${formatTimes(time)}",
        wholeDay = time.allDay,
        proposed = awaitsAnswer,
    )

private fun EventTime.busyBlock(name: String): GridBlock =
    GridBlock(
        id = "$name/$start",
        title = "Busy",
        place = null,
        color = FolderColor.Default,
        start = start,
        end = end,
        description = "$name busy, ${formatTimes(this)}",
        wholeDay = allDay,
    )
