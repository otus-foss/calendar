package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.sync.data.ChangeAction
import com.otusfoss.calendar.core.sync.data.CopyState
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.sync.data.ObjectKind
import com.otusfoss.calendar.core.sync.data.WaitingChange
import com.otusfoss.calendar.core.sync.data.deviceId
import com.otusfoss.calendar.core.sync.domain.ChangeResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

    override suspend fun setShown(
        calendar: CalendarKey,
        shown: Boolean,
    ): ChangeResult {
        val visible = mapOf("isVisible" to JsonPrimitive(shown))
        // A calendar shared with the user shows only once they also subscribe to it.
        val subscribed = if (shown) mapOf("isSubscribed" to JsonPrimitive(true)) else emptyMap()
        return update(calendar, JsonObject(visible + subscribed))
    }

    override suspend fun rename(
        calendar: CalendarKey,
        name: String,
    ): ChangeResult = update(calendar, property("name", JsonPrimitive(name)))

    override suspend fun recolor(
        calendar: CalendarKey,
        color: String?,
    ): ChangeResult = update(calendar, property("color", color?.let(::JsonPrimitive) ?: JsonNull))

    override suspend fun makeDefault(calendar: CalendarKey): ChangeResult =
        queue(calendar.account, calendar.id, ChangeAction.MakeDefault)

    override suspend fun create(
        account: AccountKey,
        name: String,
    ): ChangeResult = queue(account, deviceId(), ChangeAction.Create(property("name", JsonPrimitive(name))))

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

    private fun property(
        name: String,
        value: JsonElement,
    ) = JsonObject(mapOf(name to value))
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
