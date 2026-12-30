package com.otusfoss.calendar.core.calendars.domain

// The keys as the strings that saved state keeps, and back.

internal fun AccountKey.saved(): List<String> = listOf(loginId, accountId)

internal fun CalendarKey.saved(): List<String> = account.saved() + id

internal fun Iterator<String>.readAccount() = AccountKey(next(), next())

internal fun Iterator<String>.readCalendar() = CalendarKey(readAccount(), next())
