package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.withCalendars
import com.otusfoss.calendar.core.sync.data.ChangeAction
import com.otusfoss.calendar.core.sync.data.CopyState
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.ObjectKind
import com.otusfoss.calendar.core.sync.data.WaitingChange
import com.otusfoss.calendar.core.sync.data.deviceId
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.core.jmap.calendars.calendarPatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonObject
import kotlin.uuid.Uuid

/** The calendars of [devices], shared in [scope]. Changes go through its queue. */
class StoredCalendarRepository(
    private val devices: DeviceCalendars,
    scope: CoroutineScope,
) : CalendarRepository {
    override val accounts: StateFlow<List<CalendarAccount>?> =
        devices.copy.state
            // Events change far more often than calendars, and do not count here.
            .distinctUntilChanged(::sameCalendars)
            .map { state -> if (state.read) state.calendarAccounts() else null }
            .stateIn(scope, SharingStarted.Eagerly, null)

    override fun removed(account: AccountKey): Flow<Boolean> =
        devices.copy.state
            .distinctUntilChanged(::sameCalendars)
            .map { it.hasRemoved(account) }
            .distinctUntilChanged()

    override suspend fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ): ChangeResult = update(calendar, calendarPatch { shown(shown) })

    override suspend fun rename(
        calendar: CalendarKey,
        name: String,
    ): ChangeResult = update(calendar, calendarPatch { name(name) })

    override suspend fun recolor(
        calendar: CalendarKey,
        color: String?,
    ): ChangeResult = update(calendar, calendarPatch { color(color) })

    override suspend fun makeDefault(calendar: CalendarKey): ChangeResult =
        queue(calendar.account, calendar.id, ChangeAction.MakeDefault)

    override suspend fun create(
        account: AccountKey,
        name: String,
        color: String,
    ): ChangeResult =
        queue(
            account,
            deviceId(),
            ChangeAction.Create(
                calendarPatch {
                    name(name)
                    color(color)
                },
            ),
        )

    private suspend fun update(
        calendar: CalendarKey,
        patch: JsonObject,
    ): ChangeResult = queue(calendar.account, calendar.id, ChangeAction.Update(patch))

    private suspend fun queue(
        account: AccountKey,
        target: String,
        action: ChangeAction,
    ): ChangeResult =
        devices.queue.save {
            val id = Uuid.random().toString()
            listOf(WaitingChange(id, account.loginId, account.accountId, ObjectKind.Calendar, target, action))
        }
}

private fun CopyState.hasRemoved(account: AccountKey): Boolean {
    if (!read || loginsUnread) return false
    val login = logins[account.loginId]
    return login?.isRead != false && calendarAccounts().withCalendars.none { it.key == account }
}

internal fun sameCalendars(
    before: CopyState,
    after: CopyState,
): Boolean =
    before.read == after.read &&
        before.logins == after.logins &&
        before.accounts === after.accounts &&
        before.calendars === after.calendars &&
        before.waiting == after.waiting
