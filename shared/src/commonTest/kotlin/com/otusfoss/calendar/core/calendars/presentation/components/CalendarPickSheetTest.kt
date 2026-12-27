package com.otusfoss.calendar.core.calendars.presentation.components

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarPickSheetTest {
    private fun account(
        login: String,
        name: String,
        vararg calendars: String,
    ): CalendarAccount {
        val key = AccountKey(login, "a")
        val held =
            calendars.map { UserCalendar(CalendarKey(key, it), it, color = null, access = CalendarAccess.Full) }
        return CalendarAccount(key, name, listOf("$login@example.org"), held)
    }

    private fun details(vararg accounts: CalendarAccount): List<String> =
        accounts
            .toList()
            .twinOwners()
            .map { (key, owner) -> "${key.account.loginId} ${key.id}: $owner" }

    @Test
    fun onlyCalendarsThatShareANameSayWhoseTheyAre() =
        assertEquals(
            listOf("ruby Personal: Ruby Stein", "jonas Personal: Jonas Weber"),
            details(account("ruby", "Ruby Stein", "Personal", "Work"), account("jonas", "Jonas Weber", "Personal")),
        )

    @Test
    fun accountsOfTheSameNameShowTheirAddresses() =
        assertEquals(
            listOf("home Personal: home@example.org", "work Personal: work@example.org"),
            details(account("home", "Ruby Stein", "Personal"), account("work", "Ruby Stein", "Personal")),
        )
}
