package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapSession
import com.otusfoss.core.jmap.calendars.CalendarsCapability
import com.otusfoss.core.jmap.login.JmapLogin

/** One login's connection with the session it answered. */
internal class LoginCalendars(
    private val connection: JmapConnection,
    private val session: JmapSession,
) {
    /** The accounts that hold calendars, without their addresses. */
    val accounts: List<StoredAccount>
        get() {
            val own = session.ownCalendarAccount()
            return session.accounts
                .filterValues { JmapCapability.CALENDARS in it.capabilities }
                .map { (id, account) ->
                    StoredAccount(id, account.name, id == own, account.isReadOnly, session.mayCreateCalendar(id))
                }
        }

    fun account(accountId: String) = CalendarAccountCalls(connection, session, accountId)
}

/**
 * The login's own calendar account. Without a primary one, the first account with calendars stands in,
 * which is another user's share unless the server calls it personal.
 */
internal fun JmapSession.ownCalendarAccount(): String? =
    accountFor(JmapCapability.CALENDARS)?.takeIf {
        it == primaryAccounts[JmapCapability.CALENDARS] || accounts[it]?.isPersonal == true
    }

private fun JmapSession.mayCreateCalendar(accountId: String): Boolean =
    accountCapability(accountId, JmapCapability.CALENDARS, CalendarsCapability.serializer())?.mayCreateCalendar == true

internal suspend fun JmapConnections.calendarsOf(login: JmapLogin): LoginCalendars {
    val connection = connection(login)
    return LoginCalendars(connection, connection.session())
}

/** The calls for [account]; null when its login is gone or no longer reaches it. */
internal suspend fun JmapConnections.callsFor(account: AccountKey): CalendarAccountCalls? {
    val login = savedLogins().firstOrNull { it.id == account.loginId } ?: return null
    val calendars = calendarsOf(login)
    return calendars.takeIf { there -> there.accounts.any { it.id == account.accountId } }?.account(account.accountId)
}
