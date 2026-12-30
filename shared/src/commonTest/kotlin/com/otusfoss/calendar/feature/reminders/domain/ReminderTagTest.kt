package com.otusfoss.calendar.feature.reminders.domain

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderTagTest {
    private val event = EventKey(AccountKey("alex@studio.test", "studio"), "a/b \"c\"")

    @Test
    fun aKeyReadsBackFromItsTag() {
        listOf(OccurrenceKey(event), OccurrenceKey(event, "2026-10-14T09:30:00")).forEach { key ->
            assertEquals(key, occurrenceKeyOf(key.tag))
        }
    }

    @Test
    fun otherTextNamesNoKey() {
        assertNull(occurrenceKeyOf("studio"))
        assertNull(occurrenceKeyOf("[\"studio\"]"))
    }
}
