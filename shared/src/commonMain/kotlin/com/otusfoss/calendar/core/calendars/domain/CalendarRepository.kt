package com.otusfoss.calendar.core.calendars.domain

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The calendars of every login, from the device first and then as the servers have them. A change
 * shows in [accounts] at once, before its result is known; a refused one is taken back.
 */
interface CalendarRepository {
    /** Null until the device's copy has been read. An account without calendars is here if the user can add one. */
    val accounts: StateFlow<List<CalendarAccount>?>

    /**
     * Whether [account] is gone for good or lost its last calendar, not just missing while the device
     * could not read all it keeps.
     */
    fun removed(account: AccountKey): Flow<Boolean>

    /** Shows or hides a calendar's events, on every device of the user. */
    suspend fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ): ChangeResult

    suspend fun rename(
        calendar: CalendarKey,
        name: String,
    ): ChangeResult

    /** Gives the calendar a CSS [color], or none for null. */
    suspend fun recolor(
        calendar: CalendarKey,
        color: String?,
    ): ChangeResult

    /** Makes it the calendar its account puts new events in. */
    suspend fun makeDefault(calendar: CalendarKey): ChangeResult

    /** Adds a calendar called [name] to [account], in the CSS [color]. */
    suspend fun create(
        account: AccountKey,
        name: String,
        color: String,
    ): ChangeResult
}
