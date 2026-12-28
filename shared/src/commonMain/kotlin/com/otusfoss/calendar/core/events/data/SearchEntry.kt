package com.otusfoss.calendar.core.events.data

import com.otusfoss.calendar.core.events.domain.EventQuery
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.sync.data.patched
import com.otusfoss.calendar.core.text.words
import com.otusfoss.core.jmap.calendars.CalendarEvent

/** What search compares of an event, or of one occurrence: its words and who takes part. */
internal data class Searchable(
    val words: Set<String>,
    /** Lowercase. */
    val addresses: Set<String>,
    /** Everything the words come from, for a query that has none. */
    val text: String,
)

/** What a query asks of the words and people. */
internal class SearchTerms(
    query: EventQuery,
) {
    private val words = query.text.words()
    private val people = query.people.map { it.email.lowercase() }

    // Text without a letter or digit, such as an emoji, is looked for as it is.
    private val symbols =
        query.text
            .trim()
            .takeIf { words.isEmpty() }
            .orEmpty()

    fun matches(event: Searchable): Boolean =
        words.all { word -> event.words.any { it.startsWith(word) } } &&
            symbols in event.text &&
            event.addresses.containsAll(people)
}

/** What the index keeps of one stored event. */
internal class SearchEntry(
    val span: EventSpan?,
    /** The event as a whole, and then each occurrence that reads differently. */
    val variants: List<Searchable>,
    val people: List<Person>,
)

internal fun CalendarEvent.searchEntry(): SearchEntry {
    val reworded =
        overrides()
            .values
            .filter { patch -> patch.keys.any(::isReading) }
            .map { CalendarEvent(json.patched(it)) }
    val read = listOf(this) + reworded
    val people = read.flatMap { it.everyone() }.distinctBy { it.email.lowercase() }
    return SearchEntry(span(), read.map { it.searchable() }, people)
}

internal fun CalendarEvent.searchable(): Searchable {
    val people = everyone()
    val texts = listOf(title, notes) + places + people.flatMap { listOf(it.name.orEmpty(), it.email) }
    return Searchable(
        words = texts.flatMap { it.words() }.toSet(),
        addresses = people.map { it.email.lowercase() }.toSet(),
        text = texts.joinToString("\n"),
    )
}

private fun CalendarEvent.everyone(): List<Person> = Participation(this, emptyList()).everyone

private fun isReading(path: String): Boolean = path.substringBefore('/') in READ_PROPERTIES

private val READ_PROPERTIES = setOf("title", "description", "locations", "participants")
