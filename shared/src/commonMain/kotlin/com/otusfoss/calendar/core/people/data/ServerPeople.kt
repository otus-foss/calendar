package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.storage.DeviceStore
import com.otusfoss.calendar.core.storage.StoreSpec
import com.otusfoss.calendar.core.storage.TextCodec
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginLifecycle
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.core.storage.StringMapStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The contacts and directory entries of every login, kept in the sealed [store] so that a search
 * answers from the device. A login is read again in [scope] when its answer is old, and nobody
 * waits for that. Only a login never read is waited for, and no longer than a moment.
 */
internal class ServerPeople(
    private val connections: JmapConnections,
    store: StringMapStore,
    private val scope: CoroutineScope,
    private val work: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : LoginLifecycle {
    private val kept = DeviceStore(store, ServerPeopleStore)
    private val lock = Mutex()
    private var people: Map<String, List<ServerPerson>>? = null
    private val reads = mutableMapOf<String, Read>()

    /** What the servers of every saved login know. */
    suspend fun all(): List<ServerPerson> =
        withContext(work) {
            logins()
                .map { it.id to readOf(it.id) }
                .flatMap { (loginId, read) -> known(loginId) ?: awaited(loginId, read) }
        }

    /** The saved logins; none when they cannot be read. */
    suspend fun logins(): List<JmapLogin> =
        try {
            connections.savedLogins()
        } catch (expected: LoginStoreException) {
            emptyList()
        }

    override suspend fun connected(loginId: String) {
        lock.withLock { reads.remove(loginId)?.done?.cancel() }
        readOf(loginId)
    }

    override suspend fun removed(loginId: String) {
        lock.withLock {
            reads.remove(loginId)?.done?.cancel()
            save(loaded() - loginId)
        }
    }

    private suspend fun known(loginId: String): List<ServerPerson>? = lock.withLock { loaded()[loginId] }

    private suspend fun awaited(
        loginId: String,
        read: Read,
    ): List<ServerPerson> {
        withTimeoutOrNull(PATIENCE - read.started.elapsedNow()) { read.done.join() }
        return known(loginId).orEmpty()
    }

    /** The read of [loginId] that runs or is fresh enough, else a new one. */
    private suspend fun readOf(loginId: String): Read =
        lock.withLock {
            val last = reads[loginId]
            if (last != null && !last.old()) return@withLock last
            val next = Read(timeSource.markNow(), scope.async(work) { fetch(loginId) })
            reads[loginId] = next
            next
        }

    /** True when the server answered. A login that cannot be read keeps what the device has. */
    private suspend fun fetch(loginId: String): Boolean =
        try {
            val cards = connections.accounts(loginId, JmapCapability.CONTACTS).flatMap { it.contactPeople() }
            val directory = connections.accounts(loginId, JmapCapability.PRINCIPALS).take(1)
            val found = cards + directory.flatMap { it.principalPeople() }
            lock.withLock {
                // A free lock is taken without noticing a cancel, so a removed login could come back.
                currentCoroutineContext().ensureActive()
                save(loaded() + (loginId to found))
            }
            true
        } catch (expected: JmapException) {
            false
        } catch (expected: LoginStoreException) {
            false
        }

    // Only under the lock.
    private fun loaded(): Map<String, List<ServerPerson>> = people ?: kept.read().also { people = it }

    private fun save(next: Map<String, List<ServerPerson>>) {
        people = next
        kept.write(next)
    }

    private inner class Read(
        val started: TimeMark,
        val done: Deferred<Boolean>,
    ) {
        /** A failed read is tried again soon, a good one after a while. */
        suspend fun old(): Boolean = done.isCompleted && started.elapsedNow() > if (done.await()) MAX_AGE else RETRY
    }

    private object ServerPeopleStore : StoreSpec<String, List<ServerPerson>>(
        "people",
        TextCodec.Text,
        TextCodec.json(ListSerializer(ServerPerson.serializer())),
    )

    private companion object {
        val PATIENCE = 2.seconds
        val RETRY = 30.seconds
        val MAX_AGE = 5.minutes
    }
}
