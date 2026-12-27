package com.otusfoss.calendar.feature.imports.domain

import com.otusfoss.calendar.core.calendars.domain.CalendarAccess
import com.otusfoss.calendar.core.calendars.domain.CalendarAccount
import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.core.calendars.domain.UserCalendar
import com.otusfoss.calendar.testing.ALEX_ACCOUNT
import com.otusfoss.calendar.testing.ALEX_HOME
import com.otusfoss.calendar.testing.NINA_HOME
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ImportPlanTest {
    private val file = CalendarFile("Family", listOf("a", "b").map { FileEvent(it, "") })
    private val home = UserCalendar(ALEX_HOME, "Home")
    private val holidays =
        UserCalendar(CalendarKey(ALEX_ACCOUNT, "holidays"), "Holidays", access = CalendarAccess())
    private val account =
        CalendarAccount(ALEX_ACCOUNT, "Alex", calendars = listOf(holidays, home), mayCreateCalendar = true)

    private fun plan(
        account: CalendarAccount = this.account,
        known: Set<String> = emptySet(),
        picked: ImportTarget? = null,
    ) = plannedImport(listOf(file), account, known, picked?.let { mapOf(file to it) }.orEmpty()).single()

    @Test
    fun aFileGoesIntoANewCalendarUnlessTheUserPicksAnother() {
        assertEquals(ImportTarget.NewCalendar, plan().target)
        assertEquals(ImportTarget.Existing(ALEX_HOME), plan(picked = ImportTarget.Existing(ALEX_HOME)).target)
        assertEquals(ImportTarget.Nowhere, plan(picked = ImportTarget.Nowhere).target)
    }

    @Test
    fun anAccountThatTakesNoNewCalendarOffersThoseTheUserCanWriteTo() {
        val fixed = account.copy(mayCreateCalendar = false)

        assertEquals(listOf<ImportTarget>(ImportTarget.Existing(ALEX_HOME)), fixed.importTargets)
        assertEquals(ImportTarget.Existing(ALEX_HOME), plan(fixed).target)
    }

    @Test
    fun aPickFromAnotherAccountNoLongerCounts() {
        assertEquals(ImportTarget.NewCalendar, plan(picked = ImportTarget.Existing(NINA_HOME)).target)
    }

    @Test
    fun aPickThatItsOwnAccountLostWaitsForAnother() {
        val gone = plan(picked = ImportTarget.Existing(ALEX_HOME.copy(id = "gone")))

        assertEquals(ImportTarget.Unset, gone.target)
        assertFalse(listOf(plan(), gone).ready)
    }

    @Test
    fun onlyWhatTheAccountLacksIsImported() {
        val some = plan(known = setOf("a"))
        assertEquals(listOf("b"), some.fresh.map { it.uid })
        assertEquals(1, some.alreadyHere)

        assertEquals(ImportTarget.Nowhere, plan(known = setOf("a", "b"), picked = ImportTarget.NewCalendar).target)
    }

    @Test
    fun aPickedNewCalendarThatTheAccountNoLongerTakesWaitsForAnotherPick() {
        val fixed = account.copy(mayCreateCalendar = false)

        assertEquals(ImportTarget.Unset, plan(fixed, picked = ImportTarget.NewCalendar).target)
    }
}
