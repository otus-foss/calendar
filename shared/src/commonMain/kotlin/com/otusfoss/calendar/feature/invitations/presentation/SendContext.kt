package com.otusfoss.calendar.feature.invitations.presentation

import com.otusfoss.calendar.core.people.presentation.avatar
import com.otusfoss.core.designsystem.shared.actionbar.components.BarContext
import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.core.designsystem.shared.actionbar.components.BarWords

/**
 * Who the invites go to, shown under Send: a person's name, or how many people. Where the button's
 * [words] are too long for one line, the change they make to the time takes this line's place.
 */
internal fun Meeting.sendContext(words: SendWords): BarContext? {
    val people = state.people + state.typedNewcomers
    val first = people.firstOrNull() ?: return null
    val tight = words.change?.let { BarWords(SendInvites.label, it) }
    val second = people.getOrNull(1)
    return if (second == null) {
        BarContext(names.of(first), BarToken.Person(first.avatar), "to ${first.label}", whenTight = tight)
    } else {
        val count = "${people.size} people"
        val avatars = BarToken.People(first.avatar, people.size, second.avatar)
        BarContext(count, avatars, "to $count", whenTight = tight)
    }
}
