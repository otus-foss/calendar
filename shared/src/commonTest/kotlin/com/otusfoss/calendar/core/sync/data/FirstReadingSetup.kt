package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.LockableCache
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

/** Alex's account with events of long ago and of the coming weeks, and a device that has none of them yet. */
abstract class FirstReadingSetup {
    protected val cache = LockableCache()
    protected val device = TestDevice(ALEX, NINA, cache = cache).apply { alex.objectLimit = BATCH }
    protected val server = device.alex.accounts.getValue("a")

    protected fun TestScope.app() = start(device, CLOCK)

    protected fun DeviceCalendars.titles(): List<String> =
        events.events.value
            .orEmpty()
            .filterKeys { it.account == ALEX_ACCOUNT }
            .values
            .map { it.json.title() }
            .sorted()

    protected fun dated(
        title: String,
        inDays: Int,
        calendar: String = "home",
    ) = JsonObject(
        event(title, calendar) + ("start" to JsonPrimitive("${TODAY.plus(inDays, DateTimeUnit.DAY)}T10:00:00")),
    )

    /** Ten events a year ago, before three of the coming weeks in the order the server lists them. */
    protected fun putOldAndNear() {
        repeat(10) { server.putEvent(dated("Old $it", inDays = -365)) }
        listOf(-1, 1, 35).forEach { server.putEvent(dated("Near $it", inDays = it)) }
    }

    /** Loses the connection once [allowed] more requests of Alex's server were answered. */
    protected fun cutAfter(allowed: Int) {
        val last = device.alex.requests.size + allowed
        device.alex.beforeAnswer = { if (device.alex.requests.size + 1 >= last) device.alex.offline = true }
    }

    protected fun reconnect() {
        device.alex.beforeAnswer = {}
        device.alex.offline = false
    }

    protected suspend fun eventState() = cache.value(ALEX.id, eventStateName("a"))

    protected suspend fun keptIds() = cache.readAll(ALEX.id, CacheKind.Event).map { it.id }.sorted()

    protected suspend fun assertMatchesServer(calendars: DeviceCalendars) {
        assertEquals(server.titles().sorted(), calendars.titles())
        assertEquals(server.events.keys.sorted(), keptIds())
        assertEquals("s${server.state}", eventState())
        assertNull(cache.value(ALEX.id, firstReadName("a")))
    }

    protected fun idOf(title: String): String = server.events.keys.first { server.events[it]?.title() == title }

    protected companion object {
        const val BATCH = 3
        val TODAY = LocalDate(2026, 3, 10)
        val CLOCK =
            DeviceClock(
                object : Clock {
                    override fun now() = Instant.parse("2026-03-10T08:00:00Z")
                },
            ) { TimeZone.UTC }
    }
}
