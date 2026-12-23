package com.otusfoss.calendar.feature.invitations.domain

import com.otusfoss.calendar.core.people.domain.Person

/** The people typed into a line, and what of it does not look like an address. */
data class TypedPeople(
    val people: List<Person>,
    val rest: String,
)

/** Splits at commas and semicolons outside quotes and angle brackets, as Mail's "To" line does. */
private val PART = Regex("""(?:"[^"]*"|<[^>]*>|[^,;"<])+""")
private val NAMED = Regex("""^(.*?)\s*<([^<>]*)>$""")
private val ADDRESS = Regex("""[^@\s<>",;]+@[^@\s<>",;]+\.[^@\s<>",;.]+""")

/** Reads "nina@studio.test" and "Nina Rossi <nina@studio.test>". */
fun typedPeople(text: String): TypedPeople {
    val parts =
        PART
            .findAll(text)
            .map { it.value.trim() }
            .filter { it.isNotEmpty() }
            .map { it to person(it) }
            .toList()
    return TypedPeople(
        people = parts.mapNotNull { it.second },
        rest = parts.filter { it.second == null }.joinToString { it.first },
    )
}

private fun person(part: String): Person? {
    val named = NAMED.find(part)
    val email = (named?.groupValues?.get(2) ?: part).trim()
    if (!ADDRESS.matches(email)) return null
    val name = named?.groupValues?.get(1)?.trim('"', ' ')
    return Person(email, name?.takeIf { it.isNotEmpty() })
}
