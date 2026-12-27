package com.otusfoss.calendar.core.people.domain

/** Someone with an email address. */
data class Person(
    val email: String,
    val name: String? = null,
) {
    /** What to call them: their name, or their address without one. */
    val label: String get() = name?.ifBlank { null } ?: email

    /** What to call them where room is short: their first name, or their address up to the @. */
    val firstName: String
        get() = name?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() } ?: email.substringBefore('@')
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
