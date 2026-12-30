package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.FakeAccount
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.title
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Two devices follow one account through the same random history. The server of the second cannot
 * filter by date, so that one reads every event at once. Both must end with what the server has.
 */
class RandomFirstReadingTest {
    @Test
    fun aReadingInPartsEndsAsOneAtOnce() =
        runTest {
            repeat(HISTORIES) { seed ->
                val apps = CoroutineScope(backgroundScope.coroutineContext + Job())
                History(apps, seed).run()
                apps.cancel()
            }
        }

    private class History(
        private val scope: CoroutineScope,
        private val seed: Int,
    ) {
        private val random = Random(seed)
        private val parts = TestDevice()
        private val account: FakeAccount = parts.alex.accounts.getValue("a")
        private val atOnce =
            TestDevice().apply {
                alex.accounts["a"] = account
                alex.methodError = { _, arguments ->
                    val dated = (arguments["filter"] as? JsonObject)?.contains("after") == true
                    "unsupportedFilter".takeIf { dated }
                }
            }
        private var made = 0

        suspend fun run() {
            repeat(random.nextInt(MOST_EVENTS)) { put() }
            val devices = listOf(parts, atOnce)
            devices.forEach {
                it.alex.objectLimit = random.nextInt(2, 6)
                it.alex.queryLimit = random.nextInt(2, 12)
            }
            val apps = devices.map { it.start(scope, clock = CLOCK) }.toMutableList()
            repeat(random.nextInt(1, MOST_RUNS)) {
                devices.forEachIndexed { index, device ->
                    if (random.nextInt(3) == 0) apps[index] = device.start(scope, clock = CLOCK)
                    interrupted(device, apps[index])
                }
                if (random.nextInt(4) == 0) editHere(apps[random.nextInt(apps.size)])
                repeat(random.nextInt(4)) { change() }
                if (random.nextInt(8) == 0) account.forgotten = account.state
            }
            devices.zip(apps).forEach { (device, app) -> settle(device, app) }
        }

        /** One sync, during which the account changes and the connection may go. */
        private suspend fun interrupted(
            device: TestDevice,
            app: DeviceCalendars,
        ) {
            val last = random.nextInt(1, MOST_REQUESTS)
            var answered = 0
            device.alex.offline = false
            device.alex.beforeAnswer = {
                val before = app.ids()
                if (random.nextInt(5) == 0) change()
                if (++answered == last) device.alex.offline = true
                assertTrue(app.ids().containsAll(before), "seed $seed")
            }
            val here = app.ids()
            app.sync.refresh()
            val lost = here.filter { it in account.events } - app.ids()
            assertEquals(emptyList(), lost, "seed $seed: an event the server has was taken out")
        }

        private suspend fun settle(
            device: TestDevice,
            app: DeviceCalendars,
        ) {
            device.alex.offline = false
            device.alex.beforeAnswer = {}
            // A server that failed for a moment may need a second sync, as any device does.
            repeat(2) { app.sync.refresh() }
            val expected = account.titles().sorted()
            assertEquals(expected, app.titles(), "seed $seed")
            assertEquals("s${account.state}", device.cache.value(ALEX.id, eventStateName("a")), "seed $seed")
            assertEquals(null, device.cache.value(ALEX.id, firstReadName("a")), "seed $seed")
            assertEquals(account.events.keys, device.keptIds(), "seed $seed")
            assertEquals(expected, device.start(scope, clock = CLOCK).also { it.copy.read() }.titles(), "seed $seed")
        }

        private suspend fun TestDevice.keptIds() = cache.readAll(ALEX.id, CacheKind.Event).map { it.id }.toSet()

        private fun change() {
            // One made here and deleted before the next sync is not told by any server that follows RFC 8620.
            val some =
                account.events
                    .filterValues { !it.title().startsWith("Made") }
                    .keys
                    .randomOrNull(random)
            when (random.nextInt(3)) {
                0 -> put()
                1 -> some?.let { put(it) }
                else -> some?.let(account::removeEvent)
            }
        }

        private fun put(id: String = account.newId("e")) {
            val day = TODAY.plus(random.nextInt(-90, 90), DateTimeUnit.DAY)
            val uid = account.events[id]?.get("uid") ?: JsonPrimitive("uid-$id")
            val start = JsonPrimitive("${day}T10:00:00")
            account.putEvent(JsonObject(event("Event ${++made}") + mapOf("uid" to uid, "start" to start)), id)
        }

        /** The user makes or renames an event; the change may have to wait for the connection. */
        private suspend fun editHere(app: DeviceCalendars) {
            val some =
                app.events.events.value
                    .orEmpty()
                    .keys
                    .randomOrNull(random)
            app.events.save {
                if (some == null) create(ALEX_HOME, event("Made ${++made}")) else patch(some, titled("Edit ${++made}"))
            }
        }

        private suspend fun DeviceCalendars.ids(): Set<String> = copy.read().serverIds(ALEX_HOME.account)

        private fun DeviceCalendars.titles(): List<String> =
            events.events.value
                .orEmpty()
                .values
                .map { it.json.title() }
                .sorted()
    }

    private companion object {
        const val HISTORIES = 150
        const val MOST_EVENTS = 40
        const val MOST_RUNS = 6
        const val MOST_REQUESTS = 30
        val TODAY = LocalDate(2026, 3, 10)
        val CLOCK =
            DeviceClock(
                object : Clock {
                    override fun now() = Instant.parse("2026-03-10T08:00:00Z")
                },
            ) { TimeZone.UTC }
    }
}
