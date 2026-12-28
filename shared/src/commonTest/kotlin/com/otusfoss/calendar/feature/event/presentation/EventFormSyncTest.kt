package com.otusfoss.calendar.feature.event.presentation

import com.otusfoss.calendar.core.cache.CacheKind
import com.otusfoss.calendar.core.cache.CachedObject
import com.otusfoss.calendar.core.events.data.listed
import com.otusfoss.calendar.core.events.data.number
import com.otusfoss.calendar.core.events.data.rule
import com.otusfoss.calendar.core.events.data.stored
import com.otusfoss.calendar.core.events.data.text
import com.otusfoss.calendar.core.events.domain.Repeat
import com.otusfoss.calendar.core.events.domain.SeriesScope
import com.otusfoss.calendar.testing.ALEX_HOME
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What another device does while the form of an event is open. */
@OptIn(ExperimentalCoroutinesApi::class)
class EventFormSyncTest {
    private val open = OpenForm()
    private val server = open.server

    private suspend fun TestScope.start(event: JsonObject) = with(open) { synced(event) }

    /** The form of the [week]th date, renamed. */
    private suspend fun TestScope.renaming(week: Int): EventFormState {
        val form = with(open) { form(repository.listed()[week].key) }
        form.edit { copy(title = "Retro") }
        return form
    }

    @Test
    fun aSeriesMovedElsewhereIsRenamedWhereItIsNow() =
        runTest {
            start(standup())
            val form = renaming(1)

            server.putEvent(JsonObject(standup() + ("start" to text("2026-10-14T10:30:00"))), "s")
            with(open) { arrives() }
            form.save()
            form.pickScope(SeriesScope.This)
            open.send()

            assertEquals(listOf("14 10:30 Standup", "21 10:30 Retro", "28 10:30 Standup"), open.rows())
        }

    @Test
    fun aDateSplitOffElsewhereIsRenamedInItsNewSeries() =
        runTest {
            start(standup())
            val form = renaming(2)

            val until = rule("weekly", "until" to text("2026-10-14T09:30:00"))
            server.putEvent(stored("Standup", extra = arrayOf(until, related("uid-next", "next"))), "s")
            val next =
                stored(
                    "Standup",
                    start = "2026-10-21T10:30:00",
                    extra = arrayOf("uid" to text("uid-next"), rule("weekly"), related("uid-Standup", "first")),
                )
            server.putEvent(next, "s2")
            with(open) { arrives() }
            form.save()
            form.pickScope(SeriesScope.This)
            open.send()

            assertEquals(listOf("14 09:30 Standup", "21 10:30 Standup", "28 10:30 Retro"), open.rows())
        }

    @Test
    fun anUnreadEventIsNotADeletedOne() =
        runTest {
            start(stored("Standup"))
            val before = renaming(0).saved()
            val key =
                open.repository
                    .listed()
                    .single()
                    .key
            open.events.device.cache.write(ALEX_HOME.account.loginId) {
                put(CacheKind.Event, CachedObject("a", "s", "broken"))
            }
            open.events.device.alex.offline = true
            open.repository = with(open.events) { started() }

            val form = with(open) { form(key, before) }
            assertFalse(form.canSave)
            open.events.device.alex.offline = false
            with(open) { arrives() }
            form.save()
            open.send()

            assertEquals(listOf("Retro"), open.titles)
        }

    @Test
    fun aRemovedLeapDayComesBackAlone() =
        runTest {
            start(stored("Leap", "2024-02-29T09:30:00", extra = arrayOf(rule("yearly"))))
            val leap = LocalDate(2028, 2, 29)
            val next = LocalDate(2032, 2, 29)
            val key =
                open.repository
                    .listed(leap..leap)
                    .single()
                    .key
            val form = with(open) { form(key) }
            form.edit { copy(title = "Retro") }

            open.exclude(checkNotNull(key.recurrenceId))
            with(open) { arrives() }
            form.save()
            open.send()

            assertEquals(listOf("Leap"), open.repository.listed(next..next).map { it.title })
        }

    @Test
    fun aDateMovedOntoTheFirstOnesDayLeavesTheFirstAlone() =
        runTest {
            val noon = JsonObject(mapOf("start" to text("2026-10-14T12:00:00")))
            start(standup("recurrenceOverrides" to JsonObject(mapOf("2026-10-21T09:30:00" to noon))))
            val form = renaming(1)

            server.putEvent(stored("Standup"), "s")
            with(open) { arrives() }
            form.save()
            open.send()

            assertEquals(listOf("14 09:30 Standup", "14 12:00 Retro"), open.rows())
        }

    @Test
    fun aCalendarOfAnotherAccountIsNotSavedToOnceTheEventIsBack() =
        runTest {
            open.events.device.alex
                .account("b", "team@cal.test", own = false)
                .addCalendar("Team", "team")
            val event = stored("Standup")
            start(event)
            val form = renaming(0)

            server.putEvent(JsonObject(event + ("status" to text("cancelled"))), "s")
            with(open) { arrives() }
            val team = form.choices.flatMap { it.calendars }.first { it.key.id == "team" }
            form.edit { copy(calendar = team.key) }
            assertEquals(true, form.canSave)
            server.putEvent(event, "s")
            with(open) { arrives() }

            assertFalse(form.canSave)
        }

    private fun fortnightly() = stored("Standup", extra = arrayOf(rule("weekly", "interval" to number(2))))

    @Test
    fun aDeletedSeriesComesBackWithARuleTheFormCannotMake() =
        runTest {
            start(fortnightly())
            val form = renaming(0)
            val restored = with(open) { form(repository.listed()[0].key, form.saved()) }

            server.removeEvent("s")
            with(open) { arrives() }
            restored.save()
            open.send()

            assertEquals(listOf("14 09:30 Retro", "28 09:30 Retro"), open.rows())
        }

    @Test
    fun aRuleThatHoldsOnlyFromItsDateWaitsForAnotherRepeatOnceTheDateChanged() =
        runTest {
            start(fortnightly())
            val form = renaming(0)
            form.edit { movedTo(LocalDate(2026, 10, 15)) }

            server.removeEvent("s")
            with(open) { arrives() }

            assertFalse(form.canSave)
            assertTrue(form.lacksRule)
            form.edit { copy(repeat = Repeat.Never) }
            assertEquals(true, form.canSave)
            assertFalse(form.lacksRule)
        }
}
