package com.otusfoss.calendar.app

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.events.domain.OccurrenceKey

// The domain keys as the strings that saved state keeps, and back.

internal fun AccountKey.saved(): List<String> = listOf(loginId, accountId)

internal fun CalendarKey.saved(): List<String> = account.saved() + id

internal fun EventKey.saved(): List<String> = account.saved() + id

internal fun OccurrenceKey.saved(): List<String> = event.saved() + recurrenceId.orEmpty()

internal fun Iterator<String>.readAccount() = AccountKey(next(), next())

internal fun Iterator<String>.readCalendar() = CalendarKey(readAccount(), next())

internal fun Iterator<String>.readEvent() = EventKey(readAccount(), next())

internal fun Iterator<String>.readOccurrence() = OccurrenceKey(readEvent(), next().ifEmpty { null })
