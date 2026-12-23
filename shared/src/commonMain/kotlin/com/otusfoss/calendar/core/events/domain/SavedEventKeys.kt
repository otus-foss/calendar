package com.otusfoss.calendar.core.events.domain

import com.otusfoss.calendar.core.calendars.domain.readAccount
import com.otusfoss.calendar.core.calendars.domain.saved

// The key as the strings that saved state keeps, and back.

internal fun OccurrenceKey.saved(): List<String> = event.account.saved() + event.id + recurrenceId.orEmpty()

internal fun Iterator<String>.readOccurrence() = OccurrenceKey(EventKey(readAccount(), next()), next().ifEmpty { null })
