package com.otusfoss.calendar.feature.event.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.otusfoss.calendar.core.people.domain.Attendee
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.calendar.core.people.presentation.status
import com.otusfoss.core.designsystem.shared.contacts.components.ContactEntry
import com.otusfoss.core.designsystem.shared.pages.elements.PageHeading
import com.otusfoss.core.designsystem.shared.rows.components.EntrySize
import com.otusfoss.core.designsystem.theme.tokens.rows.EntryTokens

/** Everyone taking part, with what each one answered. */
@Composable
internal fun PeopleList(people: List<Attendee>) {
    if (people.isEmpty()) return
    Column {
        PageHeading("People")
        Column(verticalArrangement = Arrangement.spacedBy(EntryTokens.gap)) {
            people.forEach {
                ContactEntry(
                    title = it.person.label,
                    subtitle = it.status,
                    avatar = it.person.avatar,
                    taps = null,
                    size = EntrySize.Comfortable,
                )
            }
        }
    }
}
