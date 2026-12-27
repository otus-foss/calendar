package com.otusfoss.calendar.feature.imports.domain

import com.otusfoss.calendar.testing.calendarText
import com.otusfoss.calendar.testing.vevent
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class CalendarFileReaderTest {
    private fun read(
        text: String,
        name: String = "holidays.ics",
    ) = requireNotNull(readCalendarFile(name, text))

    @Test
    fun aCalendarIsNamedByItsFileOrByTheFilesName() {
        assertEquals("Family, us", read(calendarText(name = "Family\\, us")).name)
        assertEquals("holidays", read(calendarText()).name)
        assertEquals("holidays", read(calendarText(name = " ")).name)
        assertEquals("A long name", read(calendarText(name = "A lo\r\n ng name")).name)
    }

    @Test
    fun aCalendarsColorIsReadButNotAnEventsColor() {
        fun colored(line: String) =
            calendarText(vevent("a", "A", "COLOR:red")).replace("VERSION:2.0", "VERSION:2.0\r\n$line")

        assertEquals("#3d6fe3", read(colored("COLOR:#3d6fe3")).color)
        assertEquals("#3D6FE3FF", read(colored("X-APPLE-CALENDAR-COLOR:#3D6FE3FF")).color)
        assertNull(read(colored("METHOD:PUBLISH")).color)
    }

    @Test
    fun whatIsNoCalendarFileIsNotRead() {
        assertNull(readCalendarFile("page.ics", "<html>BEGIN:VCALENDAR</html>"))
        assertNull(readCalendarFile("empty.ics", ""))
    }

    @Test
    fun aByteOrderMarkAndUnixLineEndsAreRead() {
        val file = read("\uFEFF" + calendarText(vevent("a"), vevent("b")).replace("\r\n", "\n"))

        assertEquals(listOf("a", "b"), file.events.map { it.uid })
    }

    @Test
    fun aSeriesAndItsMovedDatesAreOneEvent() {
        val file =
            read(
                calendarText(
                    vevent("weekly", "Weekly", "RRULE:FREQ=WEEKLY"),
                    vevent("other"),
                    vevent("weekly", "Moved", "RECURRENCE-ID;TZID=\"a:b\":20270112T100000"),
                ),
            )

        assertEquals(listOf("weekly", "other"), file.events.map { it.uid })
        assertContains(file.events[0].text, "SUMMARY:Moved")
        assertContains(file.events[0].text, "RECURRENCE-ID")
    }

    @Test
    fun datesOfASeriesTheFileLacksStandAlone() {
        val dates = listOf("20270105T100000", "20270112T100000")
        val file = read(calendarText(*dates.map { vevent("s", "Guest", "RECURRENCE-ID:$it") }.toTypedArray()))

        assertEquals(dates.map { "s-$it" }, file.events.map { it.uid })
        file.events.forEach {
            assertContains(it.text, "UID:${it.uid}\r\n")
            assertFalse("RECURRENCE-ID" in it.text)
        }
    }

    @Test
    fun anAlarmsOwnIdIsNotTheEvents() {
        val alarm = arrayOf("BEGIN:VALARM", "UID:alarm", "TRIGGER:-PT5M", "END:VALARM")
        val file = read(calendarText(vevent(null, "Tea", *alarm), vevent("real", "Cake", *alarm)))

        assertEquals("real", file.events[1].uid)
        assertNotEquals("alarm", file.events[0].uid)
    }

    @Test
    fun anEventWithoutAnIdAlwaysGetsTheSame() {
        val text = calendarText(vevent(null, "Tea"), vevent(null, "Cake"))
        val events = read(text).events

        assertEquals(2, events.map { it.uid }.distinct().size)
        assertEquals(events.map { it.uid }, read(text).events.map { it.uid })
        assertContains(events[0].text, "UID:${events[0].uid}\r\n")
    }

    @Test
    fun aPartOfAFileKeepsItsTimeZonesAndLeavesTasksOut() {
        val zone = "BEGIN:VTIMEZONE\r\nTZID:Home\r\nBEGIN:STANDARD\r\nEND:STANDARD\r\nEND:VTIMEZONE\r\n"
        val task = "BEGIN:VTODO\r\nUID:task\r\nEND:VTODO\r\n"
        val file = read(calendarText(zone, vevent("a"), task, vevent("b")))

        assertEquals(
            "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Otus//Otus Calendar//EN\r\n$zone${vevent(
                "b",
            )}END:VCALENDAR\r\n",
            file.with(file.events.drop(1)),
        )
    }

    @Test
    fun calendarsAfterEachOtherInOneFileCountAsOne() {
        val file = read(calendarText(vevent("a"), name = "First") + calendarText(vevent("b"), name = "Second"))

        assertEquals("First", file.name)
        assertEquals(listOf("a", "b"), file.events.map { it.uid })
    }

    @Test
    fun aFileThatIsCutOffOrEndsWhatItDidNotBeginIsNotRead() {
        val whole = calendarText(vevent("a"))
        val cut = whole.substringBefore("END:VCALENDAR") + "BEGIN:VEVENT\r\nUID:b\r\n"

        listOf(cut, whole.substringBefore("END:VCALENDAR"), whole.replace("END:VEVENT\r\n", "")).forEach {
            assertNull(readCalendarFile("cut.ics", it), it)
        }
    }

    @Test
    fun aFoldedLineOfSpacesAloneIsKept() {
        val note = vevent("a", "A", "DESCRIPTION:one\r\n    \r\n two")

        assertContains(read(calendarText(note)).events.single().text, "DESCRIPTION:one\r\n    \r\n two\r\n")
    }

    @Test
    fun aLoneDateKeepsALineBreakInItsIdEscaped() {
        val date = vevent("one\\ntwo", "Guest", "RECURRENCE-ID:20270105T100000Z")

        assertContains(read(calendarText(date)).events.single().text, "UID:one\\ntwo-20270105T100000Z\r\n")
    }
}
