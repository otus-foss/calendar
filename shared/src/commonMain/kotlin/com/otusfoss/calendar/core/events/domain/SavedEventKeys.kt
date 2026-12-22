package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.readAccount
import com.otusfoss.calendar.core.calendars.domain.saved

// The keys as the strings that saved state keeps, and back.

internal fun EventKey.saved(): List<String> = account.saved() + id

internal fun OccurrenceKey.saved(): List<String> = event.saved() + recurrenceId.orEmpty()

internal fun Iterator<String>.readEvent() = EventKey(readAccount(), next())

internal fun Iterator<String>.readOccurrence() = OccurrenceKey(readEvent(), next().ifEmpty { null })
