package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.calendar.core.people.presentation.status
import com.otusfoss.core.designsystem.calendar.events.components.EventGroup
import com.otusfoss.core.designsystem.shared.contacts.components.ContactEntry
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.shared.rows.components.EntrySize

/** Everyone taking part, with what each one answered. */
@Composable
internal fun PeopleList(people: List<Attendee>) {
    if (people.isEmpty()) return
    Column {
        PageHeading("People")
        EventGroup(people) { attendee, neighbors ->
            ContactEntry(
                title = attendee.person.label,
                subtitle = attendee.status,
                avatar = attendee.person.avatar,
                taps = null,
                neighbors = neighbors,
                size = EntrySize.Comfortable,
            )
        }
    }
}
