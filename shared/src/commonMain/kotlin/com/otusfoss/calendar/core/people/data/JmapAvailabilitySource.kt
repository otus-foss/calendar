package com.otusfoss.calendar.core.people.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.people.domain.Availability
import com.otusfoss.calendar.core.people.domain.AvailabilitySource
import com.otusfoss.calendar.core.people.domain.Person
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.calendars.BusyPeriod
import com.otusfoss.core.jmap.login.LoginStoreException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Asks the server of an account when people are busy. Someone it cannot tell about is
 * [Availability.Unknown], never free. What the server said is kept for a minute, so opening
 * Availability after the invite page asks nothing again.
 */
internal class JmapAvailabilitySource(
    private val connections: JmapConnections,
    private val clock: DeviceClock = DeviceClock(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : AvailabilitySource {
    private val lock = Mutex()
    private val kept = mutableMapOf<Pair<String, String>, Answered>()

    override suspend fun of(
        people: List<Person>,
        days: LocalDateRange,
        account: AccountKey,
    ): Map<Person, Availability> {
        val zone = clock.zone()
        val from = days.start.atStartOfDayIn(zone)
        val until = days.endInclusive.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val addresses = people.map { it.email.lowercase() }.distinct()
        val busy = busy(account.loginId, addresses, from, until)
        return people.associateWith { person ->
            val periods = busy[person.email.lowercase()]
            periods?.let { Availability.Known(it.busyTimes(from, until, zone)) } ?: Availability.Unknown
        }
    }

    /** The busy periods of each address; null or no entry for one the server did not tell about. */
    private suspend fun busy(
        loginId: String,
        addresses: List<String>,
        from: Instant,
        until: Instant,
    ): Map<String, List<BusyPeriod>?> {
        val fresh =
            lock.withLock {
                kept.values.removeAll { it.at.elapsedNow() > MAX_AGE }
                addresses
                    .mapNotNull { address -> kept[loginId to address]?.let { address to it } }
                    .filter { (_, answered) -> answered.from <= from && answered.until >= until }
                    .associate { (address, answered) -> address to answered.busy }
            }
        val missing = addresses - fresh.keys
        if (missing.isEmpty()) return fresh
        val asked = ask(loginId, missing, from, until)
        lock.withLock {
            val now = timeSource.markNow()
            asked.forEach { (address, busy) -> kept[loginId to address] = Answered(from, until, busy, now) }
        }
        return fresh + asked
    }

    /** What the server said; empty when it could not be asked, which is worth asking again. */
    private suspend fun ask(
        loginId: String,
        addresses: List<String>,
        from: Instant,
        until: Instant,
    ): Map<String, List<BusyPeriod>?> =
        withTimeoutOrNull(PATIENCE) {
            try {
                val account = connections.account(loginId, JmapCapability.PRINCIPALS_AVAILABILITY)
                account?.availability(addresses, from, until)
            } catch (expected: JmapException.Unsupported) {
                addresses.associateWith { null }
            } catch (expected: JmapException) {
                null
            } catch (expected: LoginStoreException) {
                null
            }
        }.orEmpty()

    private class Answered(
        val from: Instant,
        val until: Instant,
        val busy: List<BusyPeriod>?,
        val at: TimeMark,
    )

    private companion object {
        val PATIENCE = 5.seconds
        val MAX_AGE = 1.minutes
    }
}
