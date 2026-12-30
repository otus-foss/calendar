package com.otusfoss.calendar.core.people.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey

/** Finds people to invite, among the user's contacts and everyone they already have events with. */
interface PeopleSearch {
    /**
     * Those whose name or address holds a word that starts with [query], the closest first. Nobody
     * whose address is in [without], which is in lowercase.
     */
    suspend fun search(
        query: String,
        without: Set<String>,
    ): List<Person>

    /**
     * The user's own addresses as [account] knows them: those it takes part in events as, and the
     * name it signs in with. All in lowercase.
     */
    suspend fun own(account: AccountKey): Set<String>
}
