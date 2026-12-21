package com.otusfoss.calendar.core.people.domain

/** Finds people to invite, among the user's contacts and everyone they already have events with. */
interface PeopleSearch {
    /** Those whose name or address holds a word that starts with [query], the closest first. */
    suspend fun search(query: String): List<Person>
}
