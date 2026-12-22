package com.otusfoss.calendar.core.calendars.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.core.sync.data.ChangeAction
import com.otusfoss.calendar.core.sync.data.CopyState
import com.otusfoss.calendar.core.sync.data.ObjectKind
import com.otusfoss.calendar.core.sync.data.ObjectRef
import com.otusfoss.calendar.core.sync.data.StoredAccount
import com.otusfoss.calendar.core.sync.data.mayAnswer
import com.otusfoss.calendar.core.sync.data.mayDelete
import com.otusfoss.calendar.core.sync.data.shownCalendars
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.calendars.Calendar
import com.otusfoss.core.jmap.calendars.CalendarOrder
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject

/**
 * The accounts as screens show them, with waiting changes: logins in the order they were saved, each
 * login's own account before those shared with it. An account without calendars is left out.
 */
internal fun CopyState.calendarAccounts(): List<CalendarAccount> {
    val shown = shownCalendars().entries.groupBy({ it.key.account }, { it.value })
    return logins.flatMap { (loginId, login) ->
        accounts.entries
            .filter { it.key.loginId == loginId }
            .sortedWith(AccountOrder)
            .mapNotNull { (key, account) ->
                val calendars = userCalendars(key, account, shown[key].orEmpty())
                val name = if (account.own) login.name else account.name
                val mayCreate = account.mayCreateCalendar && !account.readOnly
                CalendarAccount(key, name, account.addresses, calendars, mayCreate).takeIf { calendars.isNotEmpty() }
            }
    }
}

private val AccountOrder =
    compareByDescending<Map.Entry<AccountKey, StoredAccount>> { it.value.own }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.value.name }
        .thenBy { it.key.accountId }

private fun CopyState.userCalendars(
    key: AccountKey,
    account: StoredAccount,
    stored: List<JsonObject>,
): List<UserCalendar> =
    stored
        .mapNotNull { json -> json.calendar()?.let { it to json } }
        .sortedWith(compareBy(CalendarOrder) { it.first })
        .map { (calendar, json) ->
            val writes = !account.readOnly
            val own = CalendarKey(key, calendar.id)
            UserCalendar(
                key = own,
                name = calendar.name,
                color = calendar.color,
                shown = calendar.isSubscribed && calendar.isVisible,
                accountDefault = calendar.isDefault,
                access =
                    CalendarAccess(
                        editEvents = writes && calendar.myRights.mayWriteAll,
                        answer = writes && json.mayAnswer(),
                        delete = writes && json.mayDelete(),
                    ),
                defaultWaits = waits<ChangeAction.MakeDefault>(own),
                pending = waits<ChangeAction.Create>(own),
                formerKey = formerIds[own]?.let { CalendarKey(key, it) },
            )
        }

/** Whether a change of the kind [T] to the calendar [key] still waits to reach the server. */
private inline fun <reified T : ChangeAction> CopyState.waits(key: CalendarKey): Boolean =
    waiting.any { it.ref == ObjectRef(key.account, ObjectKind.Calendar, key.id) && it.action is T }

/** Null for an object this app cannot read, so one odd calendar does not take the others with it. */
internal fun JsonObject.calendar(): Calendar? =
    try {
        JmapJson.decodeFromJsonElement(Calendar.serializer(), this)
    } catch (expected: SerializationException) {
        null
    }
