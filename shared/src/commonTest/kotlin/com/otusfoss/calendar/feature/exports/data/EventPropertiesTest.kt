package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.core.jmap.calendars.Calendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventPropertiesTest {
    /** The lines a single event at noon writes for the properties in [json], without those every one has. */
    private fun linesOf(
        json: String,
        calendar: Calendar = WORK,
    ): List<String> =
        fileOf(eventOf(""""uid": "a", "start": "2026-10-14T12:00:00", $json"""), calendar = calendar)
            .events()
            .filterNot { it in setOf("BEGIN:VEVENT", "END:VEVENT", "UID:a") || it.startsWith("DTSTAMP") }

    private fun timesOf(json: String) =
        fileOf(eventOf(""""uid": "a", $json"""))
            .events()
            .filter { it.startsWith("DT") || it.startsWith("DUR") || it.startsWith("SHOW") }
            .drop(1)

    @Test
    fun timesInUtcInNoZoneAndInAnUnknownOne() {
        val time = """"start": "2026-10-14T12:00:00", "duration": "P1W2DT5S""""

        assertEquals(listOf("DTSTART:20261014T120000", "DURATION:P9DT5S"), timesOf(time))
        assertEquals(listOf("DTSTART:20261014T120000Z", "DURATION:P9DT5S"), timesOf("""$time, "timeZone": "Etc/UTC""""))
        val unknown = fileOf(eventOf(""""uid": "a", $time, "timeZone": "Mars/Base""""))
        assertTrue("DTSTART;TZID=Mars/Base:20261014T120000" in unknown.unfolded())
        assertFalse("BEGIN:VTIMEZONE" in unknown)
    }

    @Test
    fun aFlightEndsInItsOwnTimeZone() {
        val flight =
            """"start": "2026-10-14T12:00:00", "timeZone": "Europe/Zurich", "endTimeZone": "America/New_York", "duration": "PT9H""""

        assertEquals(
            listOf("DTSTART;TZID=Europe/Zurich:20261014T120000", "DTEND;TZID=America/New_York:20261014T150000"),
            timesOf(flight),
        )
        assertEquals(2, fileOf(eventOf(""""uid": "a", $flight""")).unfolded().count { it == "BEGIN:VTIMEZONE" })
    }

    @Test
    fun wholeDaysAreDatesEvenInATimeZone() {
        val days =
            """"start": "2026-10-14T00:00:00", "duration": "P2D", "showWithoutTime": true, "timeZone": "Europe/Zurich""""
        assertEquals(listOf("DTSTART;VALUE=DATE:20261014", "DURATION:P2D"), timesOf(days))

        val noon = """"start": "2026-10-14T12:00:00", "duration": "PT2H", "showWithoutTime": true"""
        assertEquals(
            listOf("DTSTART:20261014T120000", "DURATION:PT2H", "SHOW-WITHOUT-TIME;VALUE=BOOLEAN:TRUE"),
            timesOf(noon),
        )
    }

    @Test
    fun aRuleKeepsEveryPart() {
        val rule =
            """"recurrenceRule": {"frequency": "monthly", "interval": 2, "count": 10, "skip": "backward",
            "firstDayOfWeek": "su", "byDay": [{"day": "fr", "nthOfPeriod": -1}, {"day": "mo"}], "byMonth": ["1", "12"],
            "byMonthDay": [1, -1], "byYearDay": [100], "byWeekNo": [20], "bySetPosition": [-1], "byHour": [9],
            "byMinute": [30], "bySecond": [0]}"""

        assertEquals(
            listOf(
                "RRULE:RSCALE=GREGORIAN;FREQ=MONTHLY;INTERVAL=2;COUNT=10;BYSECOND=0;BYMINUTE=30;BYHOUR=9;" +
                    "BYDAY=-1FR,MO;BYMONTHDAY=1,-1;BYYEARDAY=100;BYWEEKNO=20;BYMONTH=1,12;BYSETPOS=-1;WKST=SU;SKIP=BACKWARD",
            ),
            linesOf(rule).drop(1),
        )
    }

    @Test
    fun aRuleCannotCarryMoreThanItsParts() {
        val sly = """"recurrenceRule": {"frequency": "daily;COUNT=1\r\nMETHOD:REQUEST"}"""
        assertEquals(emptyList(), linesOf(sly).drop(1))
    }

    @Test
    fun oneDateOfASeriesTheUserIsAloneInvitedTo() {
        val lone = """"recurrenceId": "2026-10-13T12:00:00", "recurrenceIdTimeZone": "Etc/UTC""""

        assertEquals("RECURRENCE-ID:20261013T120000Z", linesOf(lone).first())
    }

    @Test
    fun datesOfARuleTheAppCannotExpandStayWithIt() {
        val hourly =
            linesOf(
                """"recurrenceRule": {"frequency": "daily", "byHour": [9, 15]}, "recurrenceOverrides": {
                "2026-10-15T15:00:00": {"title": "Late"}, "2026-10-16T11:00:00": {}}""",
            )

        assertTrue("RDATE:20261015T150000,20261016T110000" in hourly)
        assertTrue("RECURRENCE-ID:20261015T150000" in hourly)
    }

    @Test
    fun aTimedDateMakesAWholeDaySeriesOneOfTimes() {
        val birthday =
            eventOf(
                """"uid": "a", "start": "2026-05-01T00:00:00", "showWithoutTime": true, "duration": "P1D",
                "recurrenceOverrides": {"2026-05-08T09:00:00": {}, "2026-05-08T15:00:00": {}}""",
            )

        val lines = fileOf(birthday).events()

        assertTrue("DTSTART:20260501T000000" in lines)
        assertTrue("RDATE:20260508T090000,20260508T150000" in lines)
        assertTrue("SHOW-WITHOUT-TIME;VALUE=BOOLEAN:TRUE" in lines)
    }

    @Test
    fun aYearlyDayOfTheMonthStaysInTheMonthOfTheStart() {
        val rule = """"recurrenceRule": {"frequency": "yearly", "byMonthDay": [14]}"""

        assertTrue("RRULE:FREQ=YEARLY;BYMONTHDAY=14;BYMONTH=10" in linesOf(rule))
    }

    // Expanded up to the far date, the series would not fit in memory.
    @Test
    fun aChangedDateThousandsOfYearsAheadIsWritten() {
        val lines =
            linesOf(
                """"recurrenceRule": {"frequency": "daily"}, "recurrenceOverrides": {
                "2026-10-15T12:00:00": {"title": "Soon"}, "9999-12-30T12:00:00": {"title": "Late"}}""",
            )

        assertTrue("RECURRENCE-ID:99991230T120000" in lines)
        assertFalse(lines.any { it.startsWith("RDATE") })
    }

    @Test
    fun aReminderAfterAnEventWithoutLengthCountsFromItsStart() {
        val alert = """"alerts": {"1": {"trigger": {"offset": "PT5M", "relativeTo": "end"}}}"""

        assertTrue("TRIGGER:PT5M" in linesOf(alert))
        assertTrue("TRIGGER;RELATED=END:PT5M" in linesOf(""""duration": "PT1H", $alert"""))
    }

    @Test
    fun htmlNotesComeWithPlainOnes() {
        val html =
            """
            "description": "<p><b>Hi</b>,</p>5 &lt; 6 &amp;amp;<br>Bye",
            "descriptionContentType": "text/html"
            """

        assertEquals(
            listOf(
                "STYLED-DESCRIPTION;VALUE=TEXT;FMTTYPE=text/html:<p><b>Hi</b>\\,</p>5 &lt\\; 6 &amp\\;amp\\;<br>Bye",
                "DESCRIPTION;DERIVED=TRUE:Hi\\,\\n5 < 6 &amp\\;\\nBye",
            ),
            linesOf(html).drop(1),
        )
    }

    @Test
    fun furtherPlacesAndLinksHaveTheirOwnLines() {
        val lines =
            linesOf(
                """"mainLocationId": "b", "locations": {"s": {"name": "Station"}, "b": {"name": "Harbour"}, "c": {}},
                "links": {"1": {"href": "https://a.test/plan.pdf", "rel": "enclosure", "contentType": "application/pdf",
                    "title": "Plan", "size": 20}, "2": {"href": "https://a.test/i.png", "rel": "icon", "display": {"badge": true}},
                    "3": {"href": "https://a.test", "rel": "describedby"}, "4": {"href": "https://b.test", "title": "Map"},
                    "5": {"blobId": "x", "rel": "enclosure"}},
                "categories": {"https://a.test/art": true}, "relatedTo": {"old": {"relation": {"first": true}}}""",
            )

        assertEquals(
            listOf(
                "CONCEPT;VALUE=URI:https://a.test/art",
                "RELATED-TO;RELTYPE=FIRST:old",
                "LOCATION:Harbour",
                "BEGIN:VLOCATION",
                "UID:s",
                "NAME:Station",
                "END:VLOCATION",
                "URL:https://a.test",
                "ATTACH;FMTTYPE=application/pdf;FILENAME=Plan;SIZE=20:https://a.test/plan.pdf",
                "IMAGE;VALUE=URI;DISPLAY=BADGE:https://a.test/i.png",
                "LINK;VALUE=URI;LABEL=Map:https://b.test",
            ),
            lines.drop(1),
        )
    }

    @Test
    fun noServerWritesToTheGuests() {
        val people =
            linesOf(
                """"organizerCalendarAddress": "mailto:eli@cal.test", "participants": {
                "1": {"name": "Eli", "calendarAddress": "mailto:eli@cal.test", "roles": {"owner": true}},
                "2": {"email": "room@cal.test", "kind": "location", "roles": {"informational": true}},
                "3": {"calendarAddress": "mailto:nina@cal.test", "participationStatus": "delegated",
                    "delegatedTo": {"2": true, "mailto:tom@cal.test": true}}, "4": {"name": "No address"}}""",
            ).drop(1)

        assertEquals(
            listOf(
                "ORGANIZER;CN=Eli;SCHEDULE-AGENT=NONE:mailto:eli@cal.test",
                "ATTENDEE;CUTYPE=ROOM;ROLE=NON-PARTICIPANT;PARTSTAT=NEEDS-ACTION;SCHEDULE-AGENT=NONE:mailto:room@cal.test",
                "ATTENDEE;PARTSTAT=DELEGATED;DELEGATED-TO=\"mailto:room@cal.test\",\"mailto:tom@cal.test\";" +
                    "SCHEDULE-AGENT=NONE:mailto:nina@cal.test",
            ),
            people,
        )
        assertEquals(emptyList(), linesOf(""""organizerCalendarAddress": "mailto:alex@cal.test"""").drop(1))
    }

    @Test
    fun remindersOfTheCalendarAreWrittenOut() {
        val calendar =
            calendarOf(""""name": "Work", "defaultAlertsWithTime": {"1": {"trigger": {"offset": "-PT10M"}}}""")

        assertEquals(
            listOf("BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:-PT10M", "DESCRIPTION:Reminder", "END:VALARM"),
            linesOf(""""useDefaultAlerts": true""", calendar).drop(1),
        )
    }

    @Test
    fun remindersAtAFixedTimeAfterTheEndAndByEmail() {
        val lines =
            linesOf(
                """"title": "Tea", "duration": "PT1H", "alerts": {
                "1": {"trigger": {"@type": "AbsoluteTrigger", "when": "2026-10-13T08:00:00Z"}, "acknowledged": "2026-10-13T08:01:00Z"},
                "2": {"trigger": {"offset": "PT5M", "relativeTo": "end"}, "action": "email"},
                "3": {"trigger": {"@type": "Unknown"}}, "4": {"trigger": {"offset": "PT0S"}}}""",
            )

        assertEquals(
            listOf(
                "ACTION:DISPLAY",
                "TRIGGER;VALUE=DATE-TIME:20261013T080000Z",
                "DESCRIPTION:Tea",
                "ACKNOWLEDGED:20261013T080100Z",
                "ACTION:EMAIL",
                "TRIGGER;RELATED=END:PT5M",
                "DESCRIPTION:Tea",
                "SUMMARY:Tea",
                "ATTENDEE:mailto:alex@cal.test",
                "ACTION:DISPLAY",
                "TRIGGER:PT0S",
                "DESCRIPTION:Tea",
            ),
            lines.drop(3).filterNot { it.endsWith("VALARM") },
        )
    }

    @Test
    fun aLengthThatNamesNoAmountIsNotWrittenAsNone() {
        assertEquals(listOf(null, null, ""), listOf("PT", "P", "PT0S").map { EventLength.parse(it)?.text })
    }
}
