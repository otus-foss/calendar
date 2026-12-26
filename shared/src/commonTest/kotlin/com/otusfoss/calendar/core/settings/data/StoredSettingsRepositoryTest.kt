package com.otusfoss.calendar.core.settings.data

import com.otusfoss.calendar.core.settings.domain.CalendarSettings
import com.otusfoss.calendar.core.settings.domain.ScheduleView
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.core.storage.InMemoryStringMapStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours

class StoredSettingsRepositoryTest {
    private val store = InMemoryStringMapStore()

    @Test
    fun nothingSavedGivesTheDefaults() {
        assertEquals(CalendarSettings(), StoredSettingsRepository(store).settings.value)
    }

    @Test
    fun aChangeShowsAtOnceAndOutlivesTheProcess() {
        val repository = StoredSettingsRepository(store)

        repository.change { it.copy(view = ScheduleView.Month) }
        repository.change { it.copy(defaultCalendar = ALEX_HOME, reminder = 2.hours, showsDeclined = false) }

        val expected = CalendarSettings(ScheduleView.Month, ALEX_HOME, 2.hours, showsDeclined = false)
        assertEquals(expected, repository.settings.value)
        assertEquals(expected, StoredSettingsRepository(store).settings.value)
    }

    @Test
    fun theChoicesBeforeAnUnansweredDefaultOutliveTheProcess() {
        StoredSettingsRepository(store).change { it.copy(earlierDefaults = listOf(null, ALEX_HOME)) }

        assertEquals(listOf(null, ALEX_HOME), StoredSettingsRepository(store).settings.value.earlierDefaults)
    }

    @Test
    fun noReminderStaysNone() {
        StoredSettingsRepository(store).change { it.copy(reminder = null) }

        assertEquals(null, StoredSettingsRepository(store).settings.value.reminder)
    }

    @Test
    fun aValueThatDoesNotReadCountsAsNotSet() {
        store.write(mapOf("view" to "Year", "defaultCalendar" to "{", "reminder" to "soon", "showsDeclined" to "maybe"))

        assertEquals(CalendarSettings(), StoredSettingsRepository(store).settings.value)
    }
}
