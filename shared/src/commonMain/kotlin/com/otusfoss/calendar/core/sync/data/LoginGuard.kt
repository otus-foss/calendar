package com.otusfoss.calendar.core.sync.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps work for a login from outliving it: removing a login cancels what runs for it and rejects
 * what it still tries to save, also after the same login is added again. Adapted from Mail's
 * AccountMailCache.
 */
internal class LoginGuard {
    private val lock = Mutex()
    private val logins = mutableMapOf<String, Login>()

    /** Runs [block] until [loginId] is removed or gets new credentials, which cancels it. */
    suspend fun <T> session(
        loginId: String,
        block: suspend (LoginSession) -> T,
    ): T {
        val login = login(loginId)
        val job = Job(currentCoroutineContext()[Job])
        try {
            val generation =
                lock.withLock {
                    login.require(login.generation)
                    login.jobs += job
                    login.generation
                }
            return withContext(job) { block(LoginSession(login, generation)) }
        } finally {
            withContext(NonCancellable) {
                lock.withLock { login.jobs -= job }
                job.complete()
            }
        }
    }

    /** Like [session], but a login removed or changed meanwhile only ends [block], and gives null. */
    suspend fun <T> sessionWhileSaved(
        loginId: String,
        block: suspend (LoginSession) -> T,
    ): T? =
        try {
            session(loginId, block)
        } catch (expected: CancellationException) {
            // Only the caller's own cancellation goes on.
            currentCoroutineContext().ensureActive()
            null
        }

    /** Ends every session of [loginId] and runs [then] before anything else is saved for it. */
    suspend fun close(
        loginId: String,
        then: suspend () -> Unit,
    ) = change(loginId, active = false, then)

    /** The removal stopped, so the login works again; what began before it stays canceled. */
    suspend fun reopen(loginId: String) {
        val login = login(loginId)
        lock.withLock { login.active = true }
    }

    /** The login got new credentials: what still runs with the old ones ends. */
    suspend fun renew(loginId: String) = change(loginId, active = true) {}

    private suspend fun change(
        loginId: String,
        active: Boolean,
        then: suspend () -> Unit,
    ) = withContext(NonCancellable) {
        val login = login(loginId)
        login.writes.withLock {
            lock.withLock {
                login.generation += 1
                login.active = active
                login.jobs.forEach { it.cancel(CancellationException("Login changed")) }
                login.jobs.clear()
            }
            then()
        }
    }

    private suspend fun login(loginId: String): Login = lock.withLock { logins.getOrPut(loginId) { Login() } }

    /** [lock] guards the fields; [writes] is held while something is saved or the login changes. */
    class Login {
        val writes = Mutex()
        val jobs = mutableSetOf<Job>()
        var generation = 0L
        var active = true

        fun require(expected: Long) {
            if (!active || expected != generation) throw CancellationException("Login changed")
        }
    }

    inner class LoginSession(
        private val login: Login,
        private val generation: Long,
    ) {
        /**
         * Runs [save], unless the login changed since the session began. It then finishes even when
         * the caller is canceled, so what reached the disk also shows.
         */
        suspend fun <T> commit(save: suspend () -> T): T =
            login.writes.withLock {
                lock.withLock { login.require(generation) }
                withContext(NonCancellable) { save() }
            }
    }
}
