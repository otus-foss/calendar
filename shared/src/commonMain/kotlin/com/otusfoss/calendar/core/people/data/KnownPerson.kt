package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.text.folded
import com.otusfoss.calendar.core.text.words
import kotlinx.datetime.LocalDateTime

/** What one source knows of an address, or all of them together once [oneEach] joined them. */
internal data class KnownPerson(
    val email: String,
    val name: String? = null,
    /** Whether an address book has them. */
    val contact: Boolean = false,
    /** How many events the user has with them. */
    val meetings: Int = 0,
    /** The last time the user met them; null when they never did. */
    val lastMet: LocalDateTime? = null,
)

/** One entry per address, without regard to case. A contact's name and spelling win. */
internal fun List<KnownPerson>.oneEach(): List<KnownPerson> =
    groupBy { it.email.lowercase() }.values.map { same ->
        val contactsFirst = same.sortedByDescending { it.contact }
        KnownPerson(
            email = contactsFirst.first().email,
            name = contactsFirst.firstNotNullOfOrNull { it.name?.ifBlank { null } },
            contact = same.any { it.contact },
            meetings = same.sumOf { it.meetings },
            lastMet = same.mapNotNull { it.lastMet }.maxOrNull(),
        )
    }

/** Whether each of [starts] begins a word of the name or the address. */
internal fun KnownPerson.matches(starts: List<String>): Boolean {
    val words = name.orEmpty().words() + email.words()
    return starts.all { start -> words.any { it.startsWith(start) } }
}

/** Contacts first, then those met most often, then most recently, then by name. */
internal val ClosestFirst: Comparator<KnownPerson> =
    compareByDescending<KnownPerson> { it.contact }
        .thenByDescending { it.meetings }
        .thenByDescending { it.lastMet }
        .thenBy { (it.name ?: it.email).folded() }
        .thenBy { it.email }
