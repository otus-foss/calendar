package com.otusfoss.calendar.feature.invitations.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.otusfoss.calendar.core.focus.presentation.FocusOnce
import com.otusfoss.calendar.core.people.domain.PeopleSearch
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.calendar.feature.invitations.presentation.InvitePeopleState
import com.otusfoss.core.designsystem.shared.forms.components.AddressInput
import com.otusfoss.core.designsystem.shared.forms.components.RecipientLine
import com.otusfoss.core.designsystem.shared.forms.elements.FormRowStyle
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.shared.people.components.Recipient
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PersonPickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.theme.tokens.people.AvatarTokens
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private val SEARCH_PAUSE = 300.milliseconds
private const val SUGGESTIONS = 5

/** As tall as the rows of the event form, with the first chip right after "To". */
private val ToStyle = FormRowStyle.Regular.copy(labelWidth = 0.dp)

/**
 * The "To" line with its chips, and people who match what is being typed. It takes the cursor as the
 * page opens unless [cursorPlaced] says it has had it, and again when a chip goes back into its field.
 */
@Composable
internal fun ToLine(
    state: InvitePeopleState,
    search: PeopleSearch,
    cursorPlaced: MutableState<Boolean>,
) {
    val focus = remember { FocusRequester() }
    val suggestions by produceState(emptyList<Person>(), state.typed, state.people) {
        value = emptyList()
        val query = state.typed.trim()
        if (query.isEmpty()) return@produceState
        delay(SEARCH_PAUSE)
        val chosen = state.people.map { it.email.lowercase() }.toSet()
        value = search.search(query, state.own).filterNot { it.email.lowercase() in chosen }.take(SUGGESTIONS)
    }
    var dismissed by remember { mutableStateOf<String?>(null) }
    Box {
        RecipientLine(
            label = "To",
            recipients = state.people.map { Recipient(it.label, it.avatar, it.email) },
            input = AddressInput(state.typed, state::type, state::commit, state::removeLast),
            onChipClick = {
                state.edit(it)
                // The tap leaves the field without the cursor, and the keyboard down.
                focus.requestFocus()
            },
            // The field is the line's first target for focus, as chips take none from a touch.
            modifier = Modifier.focusRequester(focus),
            style = ToStyle,
        )
        FocusOnce(focus, cursorPlaced)
        if (suggestions.isNotEmpty() && dismissed != state.typed) {
            Dropdown(onDismiss = { dismissed = state.typed }, focusable = false) {
                suggestions.forEach { person -> Suggestion(person) { state.pick(person) } }
            }
        }
    }
}

@Composable
private fun Suggestion(
    person: Person,
    onPick: () -> Unit,
) {
    PersonPickRow(person.label, person.name?.let { person.email }, PickMark(selected = false), onPick) {
        PersonAvatar(person.avatar, AvatarTokens.menuSize)
    }
}
