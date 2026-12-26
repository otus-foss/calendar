package com.otusfoss.calendar.sample

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Calendars in memory. A change applies only while [result] is not [ChangeResult.Refused]. */
class FakeCalendarRepository(
    accounts: List<CalendarAccount>? = SampleCalendars.accounts,
    var result: ChangeResult = ChangeResult.Saved,
) : CalendarRepository {
    override val accounts = MutableStateFlow(accounts)

    override fun removed(account: AccountKey) = accounts.map { all -> all != null && all.none { it.key == account } }

    override suspend fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ) = change(calendar) { it.copy(shown = shown) }

    override suspend fun rename(
        calendar: CalendarKey,
        name: String,
    ) = change(calendar) { it.copy(name = name) }

    override suspend fun recolor(
        calendar: CalendarKey,
        color: String?,
    ) = change(calendar) { it.copy(color = color) }

    override suspend fun makeDefault(calendar: CalendarKey) =
        changeAccount(calendar.account) { all ->
            val waits = result == ChangeResult.Waiting
            all.map { it.copy(accountDefault = it.key == calendar, defaultWaits = waits && it.key == calendar) }
        }

    override suspend fun create(
        account: AccountKey,
        name: String,
        color: String,
    ) = changeAccount(account) { it + UserCalendar(CalendarKey(account, name.lowercase()), name, color = color) }

    private fun change(
        key: CalendarKey,
        edit: (UserCalendar) -> UserCalendar,
    ) = changeAccount(key.account) { all -> all.map { if (it.key == key) edit(it) else it } }

    private fun changeAccount(
        key: AccountKey,
        edit: (List<UserCalendar>) -> List<UserCalendar>,
    ): ChangeResult {
        if (result == ChangeResult.Refused) return result
        accounts.update { all -> all?.map { if (it.key == key) it.copy(calendars = edit(it.calendars)) else it } }
        return result
    }
}
