package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.core.jmap.JmapException

/** Reads which accounts a login has, and what changed in each. */
internal class LoginReading(
    private val loginId: String,
    private val calendars: LoginCalendars,
    private val session: LoginGuard.LoginSession,
    private val cache: CalendarCache,
    private val copy: DeviceCopy,
) {
    /** The problem an account ran into, or null. A problem of the whole login is thrown. */
    suspend fun read(): SyncProblem? {
        val accounts = readAccounts()
        var problem: SyncProblem? = null
        var ownRead = true
        accounts.forEach { account ->
            try {
                AccountReading(AccountKey(loginId, account.id), calendars.account(account.id), session, cache, copy)
                    .read()
            } catch (error: JmapException) {
                // Every further account would fail the same way.
                if (error.problem() != SyncProblem.Server) throw error
                problem = SyncProblem.Server
                if (account.own) ownRead = false
            }
        }
        if (ownRead) markSynced()
        return problem
    }

    /** Takes the session's accounts, and drops what belonged to one that is gone. */
    private suspend fun readAccounts(): List<StoredAccount> {
        val known = copy.read().accounts
        val now =
            calendars.accounts.map {
                it.copy(addresses = known[AccountKey(loginId, it.id)]?.addresses.orEmpty())
            }
        val gone = known.keys.filter { key -> key.loginId == loginId && now.none { it.id == key.accountId } }
        session.commit {
            cache.save(loginId) {
                gone.forEach { dropAccount(it.accountId) }
                putAccounts(now)
            }
            copy.update { it.withAccounts(loginId, now) }
        }
        return now
    }

    private suspend fun markSynced() =
        session.commit {
            cache.save(loginId) { putValue(SYNCED, "true") }
            copy.update { state ->
                val login = state.logins[loginId] ?: return@update state
                state.copy(logins = state.logins + (loginId to login.copy(synced = true)))
            }
        }
}
