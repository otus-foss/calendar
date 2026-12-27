package com.otusfoss.calendar.core.people.domain

import com.otusfoss.core.avatar.shownName

/** Someone with an email address. */
data class Person(
    val email: String,
    val name: String? = null,
) {
    /** What to call them: their name, or their address without one or with one that reads as another address. */
    val label: String get() = shownName(name.orEmpty(), email)

    /** What to call them where room is short: their first name, or their address up to the @. */
    val firstName: String
        get() = if (label == email) email.substringBefore('@') else label.trim().substringBefore(' ')
}

/** What someone said to an invitation. */
enum class Answer { Accepted, Maybe, Declined }

/** Someone taking part in an event. */
data class Attendee(
    val person: Person,
    /** Null while they have not answered. */
    val answer: Answer? = null,
    val organizer: Boolean = false,
    /** Whether this is the user. */
    val me: Boolean = false,
    /** The address their calendar knows them by, where it is not the one of [person]. */
    val calendarAddress: String? = null,
)
