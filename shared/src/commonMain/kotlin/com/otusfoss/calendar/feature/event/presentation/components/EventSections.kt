package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.events.domain.Occurrence
import com.otusfoss.calendar.core.events.presentation.shownTitle
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.presentation.status
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.avatar.ui.presentation.toChipAvatar
import com.otusfoss.core.dateformat.paddedClockTime
import com.otusfoss.core.designsystem.calendar.events.components.EventGroup
import com.otusfoss.core.designsystem.calendar.events.components.EventRow
import com.otusfoss.core.designsystem.shared.contacts.components.ContactEntry
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.HoldMenu
import com.otusfoss.core.designsystem.shared.rows.components.EntrySize
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.typography.TypeScale

/** What an event of "Also at this time" does: open on a tap, and offer its actions when held. */
internal class OtherEvents(
    val calendar: (Occurrence) -> UserCalendar?,
    val open: (Occurrence) -> Unit,
    val held: (Occurrence) -> List<UiAction>,
)

@Composable
internal fun AlsoAtThisTime(
    events: List<Occurrence>,
    others: OtherEvents,
) {
    if (events.isEmpty()) return
    Section("Also at this time") {
        EventGroup(events) { event, neighbors ->
            HoldMenu(others.held(event)) { onHold ->
                val allDay = event.time.allDay
                EventRow(
                    title = event.shownTitle,
                    start = if (allDay) "All day" else paddedClockTime(event.time.start.time),
                    calendar = others.calendar(event)?.name.orEmpty(),
                    color = FolderColor.nearest(event.color),
                    onClick = { others.open(event) },
                    end = if (allDay) null else paddedClockTime(event.time.end.time),
                    place = event.place,
                    proposed = event.awaitsAnswer,
                    neighbors = neighbors,
                    onLongClick = onHold,
                )
            }
        }
    }
}

/** Everyone taking part, with what each one answered. */
@Composable
internal fun PeopleList(people: List<Attendee>) {
    if (people.isEmpty()) return
    Section("People") {
        EventGroup(people) { attendee, neighbors ->
            val person = attendee.person
            ContactEntry(
                title = person.label,
                subtitle = attendee.status,
                avatar = ResolvedAvatar(generatedAvatar(person.name.orEmpty(), person.email)).toChipAvatar(),
                taps = null,
                neighbors = neighbors,
                size = EntrySize.Comfortable,
            )
        }
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Text(
            title,
            Modifier.padding(start = PageTokens.textInset, top = Spacing.l, end = PageTokens.textInset).semantics {
                heading()
            },
            fontSize = TypeScale.title,
            fontWeight = FontWeight.SemiBold,
        )
        content()
    }
}
