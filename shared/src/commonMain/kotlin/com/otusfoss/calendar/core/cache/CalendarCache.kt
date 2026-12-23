package com.otusfoss.calendar.core.cache

/** The kinds of server objects Calendar keeps on the device. */
enum class CacheKind {
    /** `Calendar` objects (JMAP Calendars, section 4), as the server sent them. */
    Calendar,

    /** `CalendarEvent` objects (section 5), as the server sent them. */
    Event,
}

/** One kept object: the JMAP account and id it has at its server, and its JSON text. */
data class CachedObject(
    val accountId: String,
    val id: String,
    val json: String,
)

/**
 * What Calendar keeps of each login's calendars on the device, so they show before the server
 * answers and stay readable offline. It stores server objects as JSON text by login, JMAP account,
 * kind, and id, and named values such as sync states. It knows nothing of JMAP.
 */
interface CalendarCache {
    /**
     * Every object of [kind] the cache holds for [loginId], of all its accounts. [unopened] is told
     * the account of each row that is kept but no longer opens, which the result leaves out.
     */
    suspend fun readAll(
        loginId: String,
        kind: CacheKind,
        unopened: (accountId: String) -> Unit = {},
    ): List<CachedObject>

    /** The value saved under [key], such as an account's event state; null when none is. */
    suspend fun value(
        loginId: String,
        key: String,
    ): String?

    /** Applies [changes] together: either all of them are saved or none is. */
    suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    )

    /** Removes everything kept for [loginId], such as when the login is removed. */
    suspend fun forget(loginId: String)
}

/** The changes of one [CalendarCache.write]. */
interface CacheWrite {
    /** Saves [item] as an object of [kind], replacing one saved before. */
    fun put(
        kind: CacheKind,
        item: CachedObject,
    )

    fun remove(
        kind: CacheKind,
        accountId: String,
        ids: Collection<String>,
    )

    /** Removes every object of [kind] in [accountId]. */
    fun clear(
        kind: CacheKind,
        accountId: String,
    )

    /** Saves [value] under [key]; null removes it. */
    fun putValue(
        key: String,
        value: String?,
    )
}
