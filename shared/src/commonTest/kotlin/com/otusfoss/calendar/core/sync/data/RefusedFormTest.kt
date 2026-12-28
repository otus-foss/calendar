package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.sync.domain.ChangeResult
import com.otusfoss.calendar.testing.ALEX
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.NINA
import com.otusfoss.calendar.testing.TestDevice
import com.otusfoss.calendar.testing.alexEvent
import com.otusfoss.calendar.testing.event
import com.otusfoss.calendar.testing.patch
import com.otusfoss.calendar.testing.start
import com.otusfoss.calendar.testing.titled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What was typed for an event that is refused stays on the device until the user has dealt with it. */
class RefusedFormTest {
    private val device = TestDevice(ALEX, NINA)
    private val server = device.alex.accounts.getValue("a")
    private val typed = listOf("Lunch", "at noon")

    private suspend fun TestScope.synced(): DeviceCalendars = start(device).also { it.sync.refresh() }

    private suspend fun DeviceCalendars.forms(): List<List<String>> {
        copy.read()
        return refusedForms.all.first().map { it.text }
    }

    private fun refuse() {
        device.alex.offline = false
        device.alex.setError = { _, _ -> "forbidden" }
    }

    @Test
    fun aFormRefusedDuringASyncIsKeptOverARestart() =
        runTest {
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save(typed) { create(ALEX_HOME, event("Lunch")) }
            refuse()
            calendars.sendWaiting()

            val restarted = start(device)

            assertEquals(listOf(typed), restarted.forms())
            assertEquals(emptyMap(), restarted.copy.state.value.unheard, "its form tells the refusal")
        }

    @Test
    fun aFormThatWasDealtWithDoesNotComeBack() =
        runTest {
            val calendars = synced()
            refuse()
            calendars.events.save(typed) { create(ALEX_HOME, event("Lunch")) }

            calendars.refusedForms.drop(
                calendars.refusedForms.all
                    .first()
                    .single()
                    .id,
            )

            assertEquals(emptyList(), calendars.forms())
            assertEquals(emptyList(), start(device).forms())
        }

    @Test
    fun ofTwoRefusedEditsOfAnEventTheLastFormIsKept() =
        runTest {
            val lunch = server.putEvent(event("Lunch"))
            val calendars = synced()
            device.alex.offline = true
            calendars.events.save { create(ALEX_HOME, event("Other")) }
            calendars.events.save(listOf("Dinner")) { patch(alexEvent(lunch), titled("Dinner")) }
            calendars.events.save(listOf("Supper")) { patch(alexEvent(lunch), titled("Supper")) }
            refuse()
            calendars.sendWaiting()

            assertEquals(listOf("Supper"), calendars.forms().last())
        }

    @Test
    fun aFormTheFullDeviceCouldNotTakeIsStillOffered() =
        runTest {
            val calendars = synced()
            device.full = true

            val result = calendars.events.save(typed) { create(ALEX_HOME, event("Lunch")) }

            assertEquals(ChangeResult.Refused, result)
            assertEquals(listOf(typed), calendars.forms())
        }

    @Test
    fun aRemovedLoginTakesItsFormsWithIt() =
        runTest {
            val calendars = synced()
            refuse()
            calendars.events.save(typed) { create(ALEX_HOME, event("Lunch")) }

            calendars.removing(ALEX.id)
            calendars.removed(ALEX.id)

            assertEquals(emptyList(), calendars.forms())
        }

    @Test
    fun aRefusedFormCountsAsLostWithItsLogin() =
        runTest {
            val calendars = synced()
            refuse()

            calendars.events.save(typed) { create(ALEX_HOME, event("Lunch")) }

            assertEquals(1, calendars.waitingCount(ALEX.id))
            assertEquals(0, calendars.waitingCount(NINA.id))
        }
}
