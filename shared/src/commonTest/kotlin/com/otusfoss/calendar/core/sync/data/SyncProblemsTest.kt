package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CacheStorageException
import com.otusfoss.calendar.core.cache.CacheWrite
import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.core.sync.domain.SyncProblem
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.Gate
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.title
import com.otusfoss.core.jmap.login.LoginLifecycleException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncProblemsTest {
    private val device = TestDevice(ALEX, NINA)
    private val alex = device.alex.accounts.getValue("a")
    private val nina = device.nina.accounts.getValue("a")

    private fun DeviceCalendars.titles() =
        events.events.value
            .orEmpty()
            .values
            .map { it.json.title() }
            .toSet()

    @Test
    fun aServerOutOfReachLeavesTheOtherLoginsAlone() =
        runTest {
            alex.putEvent(event("Lunch"))
            nina.putEvent(event("Run"))
            device.alex.offline = true
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(setOf("Run"), calendars.titles())
            assertEquals(SyncProblem.Offline, calendars.sync.status.value.problem)
            assertEquals(setOf(ALEX.id), calendars.sync.status.value.failed)
            assertTrue(calendars.sync.status.value.loaded)
            assertFalse(calendars.sync.status.value.complete)

            device.alex.offline = false
            calendars.sync.refresh()

            assertEquals(setOf("Lunch", "Run"), calendars.titles())
            assertNull(calendars.sync.status.value.problem)
            assertTrue(calendars.sync.status.value.complete)
        }

    @Test
    fun aRejectedPasswordIsToldOverAServerThatIsAway() =
        runTest {
            device.alex.rejectsSignIn = true
            device.nina.offline = true
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(SyncProblem.SignIn, calendars.sync.status.value.problem)
            assertEquals(false, calendars.sync.status.value.loaded)
            assertEquals(false, calendars.sync.status.value.running)
        }

    @Test
    fun anAccountTheServerFailsOnDoesNotStopTheOthers() =
        runTest {
            alex.putEvent(event("Lunch"))
            val shared = device.alex.account("b", "nina@cal.test", own = false)
            shared.putEvent(event("Planning", shared.addCalendar("Team")))
            device.alex.methodError = { method, arguments ->
                "serverFail".takeIf { method == "CalendarEvent/query" && "\"b\"" == arguments["accountId"].toString() }
            }
            val calendars = start(device)

            calendars.sync.refresh()

            assertEquals(setOf("Lunch"), calendars.titles())
            assertEquals(SyncProblem.Server, calendars.sync.status.value.problem)
        }

    @Test
    fun aServerThatAsksToWaitKeepsWhereItWas() =
        runTest {
            alex.putEvent(event("Lunch"))
            val calendars = start(device)
            calendars.sync.refresh()
            val fullReads = device.alex.calls("CalendarEvent/query")
            device.alex.methodError = { method, _ ->
                "serverUnavailable".takeIf { method == "CalendarEvent/changes" }
            }
            alex.putEvent(event("Dinner"))

            calendars.sync.refresh()
            assertEquals(SyncProblem.Server, calendars.sync.status.value.problem)

            device.alex.methodError = { _, _ -> null }
            calendars.sync.refresh()

            assertEquals(setOf("Lunch", "Dinner"), calendars.titles())
            assertEquals(fullReads, device.alex.calls("CalendarEvent/query"))
        }

    @Test
    fun aServerThatReadsButTakesNoChangesIsTold() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            device.alex.methodError = { method, _ -> "serverUnavailable".takeIf { method == "CalendarEvent/set" } }
            calendars.events.save { create(ALEX_HOME, event("Lunch")) }

            calendars.sync.refresh()
            assertEquals(SyncProblem.Server, calendars.sync.status.value.problem)

            device.alex.methodError = { _, _ -> null }
            calendars.sync.refresh()
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun loginsReadSideBySideKeepEachOthersAccounts() =
        runTest {
            val slow =
                object : CalendarCache by InMemoryCalendarCache() {
                    override suspend fun write(
                        loginId: String,
                        changes: CacheWrite.() -> Unit,
                    ) = repeat(YIELDS) { yield() }
                }
            val device = TestDevice(ALEX, NINA, cache = slow)
            val calendars = start(device)

            calendars.sync.refresh()

            val addresses =
                calendars.copy.state.value.accounts.values
                    .map { it.addresses }
            assertEquals(listOf(listOf("alex@cal.test"), listOf("nina@home.test")), addresses.sortedBy { it.first() })
        }

    @Test
    fun aLoginRemovedWhileItSyncsLeavesNothing() =
        runTest {
            alex.putEvent(event("Lunch"))
            nina.putEvent(event("Run"))
            val calendars = start(device)
            val gate = Gate(device.alex, "CalendarEvent/query")
            val refresh = launch { calendars.sync.refresh() }
            gate.awaitRequest()

            calendars.removing(ALEX.id)
            device.logins.remove(ALEX.id)
            calendars.removed(ALEX.id)
            gate.open()
            refresh.join()

            assertEquals(setOf("Run"), calendars.titles())
            assertEquals(emptyList(), device.cache.readAll(ALEX.id, CacheKind.Event))
            assertEquals(emptyList(), device.cache.readAll(ALEX.id, CacheKind.Calendar))
            assertNull(calendars.sync.status.value.problem)
        }

    @Test
    fun onceTheLastLoginIsGoneNothingIsConnected() =
        runTest {
            val calendars = start(device)
            calendars.sync.refresh()
            assertTrue(calendars.sync.status.value.connected)

            listOf(ALEX.id, NINA.id).forEach { login ->
                calendars.removing(login)
                device.logins.remove(login)
                calendars.removed(login)
            }
            val restarted = start(device)
            restarted.sync.refresh()

            assertFalse(calendars.sync.status.value.connected)
            assertFalse(restarted.sync.status.value.connected)
        }

    @Test
    fun loginsThatCannotBeReadMayStillBeThere() =
        runTest {
            device.loginsLocked = true
            val calendars = start(device)

            calendars.sync.refresh()

            assertTrue(calendars.sync.status.value.connected)
            assertEquals(SyncProblem.Accounts, calendars.sync.status.value.problem)
        }

    @Test
    fun aLoginThatCannotBeErasedStopsItsRemovalAndKeepsWorking() =
        runTest {
            val broken =
                object : CalendarCache by InMemoryCalendarCache() {
                    override suspend fun forget(loginId: String): Unit =
                        throw CacheStorageException(IllegalStateException("locked"))
                }
            val device = TestDevice(cache = broken)
            val account = device.alex.accounts.getValue("a")
            val calendars = start(device)
            calendars.sync.refresh()

            assertFailsWith<LoginLifecycleException> { calendars.removing(ALEX.id) }
            calendars.removeFailed(ALEX.id)
            account.putEvent(event("Lunch"))
            calendars.sync.refresh()

            assertEquals(setOf("Lunch"), calendars.titles())
        }

    @Test
    fun aRefreshCanceledRightAfterASaveStillShowsWhatItSaved() =
        runTest {
            val saved = CompletableDeferred<Unit>()
            val back = CompletableDeferred<Unit>()
            val kept = InMemoryCalendarCache()
            val slow =
                object : CalendarCache by kept {
                    override suspend fun write(
                        loginId: String,
                        changes: CacheWrite.() -> Unit,
                    ) {
                        kept.write(loginId, changes)
                        val events = kept.readAll(loginId, CacheKind.Event)
                        if (events.isNotEmpty() && saved.complete(Unit)) back.await()
                    }
                }
            val device = TestDevice(cache = slow)
            device.alex.accounts
                .getValue("a")
                .putEvent(event("Lunch"))
            val calendars = start(device)
            val refresh = launch { calendars.sync.refresh() }
            saved.await()

            refresh.cancel()
            back.complete(Unit)
            refresh.join()
            calendars.sync.refresh()

            assertEquals(setOf("Lunch"), calendars.titles())
        }

    private companion object {
        const val YIELDS = 5
    }
}
