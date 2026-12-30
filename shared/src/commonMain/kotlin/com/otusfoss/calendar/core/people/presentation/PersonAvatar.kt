package com.otusfoss.calendar.core.people.presentation

import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.avatar.ui.presentation.toChipAvatar
import com.otusfoss.core.designsystem.shared.people.components.ChipAvatar

/** The person's initials on their color. */
internal val Person.avatar: ChipAvatar
    get() = ResolvedAvatar(generatedAvatar(name.orEmpty(), email)).toChipAvatar()
