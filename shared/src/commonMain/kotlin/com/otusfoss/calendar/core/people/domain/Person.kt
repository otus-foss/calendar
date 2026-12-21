package com.otusfoss.calendar.core.people.domain

/** Someone with an email address. */
data class Person(
    val email: String,
    val name: String? = null,
) {
    /** What to call them: their name, or their address without one. */
    val label: String get() = name?.ifBlank { null } ?: email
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
)
