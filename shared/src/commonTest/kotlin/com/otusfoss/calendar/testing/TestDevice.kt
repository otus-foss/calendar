package com.otusfoss.calendar.testing

import com.otusfoss.calendar.core.cache.CalendarCache
import com.otusfoss.calendar.core.cache.InMemoryCalendarCache
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.sync.data.DeviceCalendars
import com.otusfoss.calendar.core.time.DeviceClock
import com.otusfoss.core.accounts.data.JmapAccountRepository
import com.otusfoss.core.accounts.domain.AccountRepository
import com.otusfoss.core.accounts.domain.AccountService
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.InMemoryStringMapStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Alex's login at `cal.test`: one account `a` with the calendar `home`. */
val ALEX = JmapLogin("alex", "https://cal.test/jmap/session", "alex@cal.test", "Alex")

/** Nina's login at `home.test`: one account `a` with the calendar `home`. */
val NINA = JmapLogin("nina", "https://home.test/jmap/session", "nina@home.test", "Nina Rossi")

val ALEX_ACCOUNT = AccountKey(ALEX.id, "a")
val NINA_ACCOUNT = AccountKey(NINA.id, "a")
val ALEX_HOME = CalendarKey(ALEX_ACCOUNT, "home")
val NINA_HOME = CalendarKey(NINA_ACCOUNT, "home")

/** One run of the app on [device], which the test's end stops. */
fun TestScope.start(
    device: TestDevice,
    clock: DeviceClock = DeviceClock(),
): DeviceCalendars = device.start(backgroundScope, clock = clock)

/** The key of an event the server named [id] in Alex's own account. */
fun alexEvent(id: String) = EventKey(ALEX_ACCOUNT, id)

/**
 * A device with its logins, cache, and stores, and the servers it reaches. [start] is one run of the
 * app; starting again over the same device is a restart.
 */
class TestDevice(
    vararg logins: JmapLogin = arrayOf(ALEX),
    val cache: CalendarCache = InMemoryCalendarCache(),
) {
    val logins = InMemoryLoginStore().apply { logins.forEach { save(it, PASSWORD) } }

    /** Whether the saved logins fail to read, as while the device keeps their store locked. */
    var loginsLocked = false

    private val loginStore =
        object : LoginStore by this.logins {
            override fun logins(): List<JmapLogin> {
                if (loginsLocked) throw LoginStoreException("locked")
                return this@TestDevice.logins.logins()
            }
        }

    val alex = server("cal.test", "alex@cal.test")
    val nina = server("home.test", "nina@home.test")

    /** Whether the device's storage is full, so its stores keep what they had. */
    var full = false

    /** The device's sealed stores by name. */
    val stores = mutableMapOf<String, InMemoryStringMapStore>()

    fun start(
        scope: CoroutineScope,
        work: CoroutineContext = EmptyCoroutineContext,
        syncing: CoroutineContext = work,
        clock: DeviceClock = DeviceClock(),
        wake: () -> Unit = {},
    ): DeviceCalendars =
        DeviceCalendars(
            JmapConnections(JmapClient(engine()), loginStore, EmptyCoroutineContext),
            cache,
            stores = { name, _ -> stores.getOrPut(name) { FillingStore() } },
            scope = scope,
            io = EmptyCoroutineContext,
            work = work,
            syncing = syncing,
            wake = wake,
            clock = clock,
        )

    /** The accounts as the app signs in to and out of them, which [calendars] follow. */
    fun accounts(calendars: DeviceCalendars): AccountRepository {
        val client = JmapClient(engine())
        val connections = JmapConnections(client, loginStore, EmptyCoroutineContext)
        val service = AccountService("calendars", JmapCapability.CALENDARS, "Calendar")
        return JmapAccountRepository(client, connections, loginStore, service, listOf(calendars), EmptyCoroutineContext)
    }

    /** As Android's preferences, it says only through [commit] that nothing was stored. */
    private inner class FillingStore : InMemoryStringMapStore() {
        override fun write(values: Map<String, String>) {
            if (!full) super.write(values)
        }

        override fun commit(values: Map<String, String>): Boolean = !full && super.commit(values)
    }

    private fun server(
        host: String,
        address: String,
    ) = FakeCalendarServer(host).apply { account("a", address).addCalendar("Home", "home") }

    private fun engine() =
        MockEngine(
            MockEngineConfig().apply {
                // The servers are plain maps, and an import and a sync ask them at the same time.
                dispatcher = Dispatchers.Default.limitedParallelism(1)
                addHandler { request ->
                    val server = listOf(alex, nina).first { it.host == request.url.host }
                    if (server.offline) throw IOException("No network")
                    val json = headersOf(HttpHeaders.ContentType, "application/json")
                    when {
                        server.broken -> {
                            respond("", HttpStatusCode.InternalServerError)
                        }

                        server.rejectsSignIn -> {
                            respond("", HttpStatusCode.Unauthorized)
                        }

                        request.url.encodedPath == "/jmap/session" -> {
                            respond(server.session(), headers = json)
                        }

                        request.url.encodedPath.startsWith("/jmap/upload/") -> {
                            respond(server.files.upload(request.body.toByteArray().decodeToString()), headers = json)
                        }

                        else -> {
                            respond(server.answer((request.body as TextContent).text), headers = json)
                        }
                    }
                }
            },
        )

    private companion object {
        const val PASSWORD = "secret"
    }
}
