package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarStatesTest {
    private val studio = AccountKey("studio", "c1")

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun aChoiceHoldsWhileTheAccountsLoadAndAfter() =
        runTest {
            val states = states("studio", "home")
            states.chosenAccount = studio

            assertEquals(studio, states.chosenAccount)
            advanceUntilIdle()
            assertEquals(studio, states.chosenAccount)
        }

    @Test
    fun theChoiceOfARemovedAccountFallsBackToEveryAccount() =
        runTest {
            val states = states("home")
            states.chosenAccount = studio
            advanceUntilIdle()

            assertNull(states.chosenAccount)
        }

    @Test
    fun theChoiceStaysWhileTheSavedAccountsCannotBeRead() =
        runTest {
            val states = states(UnreadableLogins)
            states.chosenAccount = studio
            advanceUntilIdle()

            assertEquals(studio, states.chosenAccount)
        }

    @Test
    fun aRemovalAnEarlierProcessLeftIsFinished() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val removals = InMemoryStringMapStore().apply { write(mapOf("ada" to "")) }
            val stores =
                CalendarDeviceStores(
                    sealed = { name, _ -> if (name == "removals") removals else InMemoryStringMapStore() },
                )

            CalendarServices(logins, stores = stores, io = dispatcher, computing = dispatcher)
                .accounts
                .finishRemovals()

            assertEquals(emptyList(), logins.logins())
            assertEquals(emptyMap(), removals.read())
        }

    /** The states of a device with an account per name in [logins]. */
    private fun TestScope.states(vararg logins: String) = states(SavedLogins(logins.toList()))

    private fun TestScope.states(logins: LoginStore): CalendarStates {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val services = CalendarServices(logins, io = dispatcher, computing = dispatcher)
        var chosen: AccountKey? = null
        return CalendarStates(services, CoroutineScope(dispatcher), { chosen }, { chosen = it })
    }

    private object UnreadableLogins : LoginStore by InMemoryLoginStore() {
        override fun logins(): List<JmapLogin> = throw LoginStoreException("locked")
    }

    /** Logins without a password, so loading the accounts asks no server. */
    private class SavedLogins(
        private val names: List<String>,
    ) : LoginStore by InMemoryLoginStore() {
        override fun logins() = names.map { JmapLogin(it, "https://cal.$it.test/jmap", "alex@$it.test", it) }
    }
}
