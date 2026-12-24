package com.otusfoss.calendar.feature.exports.data

import kotlin.test.Test
import kotlin.test.assertEquals

/** Whole files, so nothing in them changes unseen. */
class CalendarFileTextTest {
    @Test
    fun aMeetingWithGuests() {
        val meeting =
            eventOf(
                """"uid": "review", "title": "Poster review", "description": "Bring prints.\nRoom is small; be early.",
                "start": "2026-10-14T15:00:00", "timeZone": "Europe/Zurich", "duration": "PT1H30M", "sequence": 2,
                "created": "2026-09-01T08:00:00Z", "updated": "2026-10-01T08:15:00.250Z", "status": "confirmed",
                "privacy": "private", "color": "teal", "priority": 1, "keywords": {"Studio": true, "Print, web": true},
                "locations": {"1": {"name": "Atelier, 2nd floor", "coordinates": "geo:47.3769,8.5417"}},
                "virtualLocations": {"1": {"uri": "https://meet.test/a?b=1,2", "name": "Video: main room",
                    "features": {"video": true, "audio": true}}},
                "organizerCalendarAddress": "mailto:alex@cal.test",
                "participants": {
                    "1": {"name": "Alex Weber", "calendarAddress": "mailto:alex@cal.test",
                        "roles": {"owner": true, "chair": true}, "participationStatus": "accepted"},
                    "2": {"name": "Rossi: \"Nina\"", "calendarAddress": "mailto:nina@cal.test",
                        "roles": {"attendee": true, "optional": true}, "expectReply": true}},
                "alerts": {"1": {"trigger": {"offset": "-PT15M"}, "action": "display"}}""",
            )

        val expected =
            workFile(
                ZURICH,
                """
                BEGIN:VEVENT
                UID:review
                DTSTAMP:20261001T081500Z
                CREATED:20260901T080000Z
                LAST-MODIFIED:20261001T081500Z
                SEQUENCE:2
                DTSTART;TZID=Europe/Zurich:20261014T150000
                DURATION:PT1H30M
                SUMMARY:Poster review
                DESCRIPTION:Bring prints.\nRoom is small\; be early.
                STATUS:CONFIRMED
                CLASS:PRIVATE
                PRIORITY:1
                COLOR:teal
                CATEGORIES:Studio,Print\, web
                LOCATION:Atelier\, 2nd floor
                GEO:47.3769;8.5417
                CONFERENCE;VALUE=URI;FEATURE=VIDEO,AUDIO;LABEL="Video: main room":https://m
                 eet.test/a?b=1,2
                ORGANIZER;CN=Alex Weber;SCHEDULE-AGENT=NONE:mailto:alex@cal.test
                ATTENDEE;CN=Alex Weber;ROLE=CHAIR;PARTSTAT=ACCEPTED;SCHEDULE-AGENT=NONE:mai
                 lto:alex@cal.test
                ATTENDEE;CN="Rossi: ^'Nina^'";ROLE=OPT-PARTICIPANT;PARTSTAT=NEEDS-ACTION;RS
                 VP=TRUE;SCHEDULE-AGENT=NONE:mailto:nina@cal.test
                BEGIN:VALARM
                ACTION:DISPLAY
                TRIGGER:-PT15M
                DESCRIPTION:Poster review
                END:VALARM
                END:VEVENT
                """,
            )
        assertEquals(expected, fileOf(meeting))
    }

    @Test
    fun aSeriesAcrossAClockChangeWithAMovedAndACancelledDate() {
        val series =
            eventOf(
                """"uid": "lunch", "title": "Team lunch", "start": "2026-10-19T12:00:00", "timeZone": "Europe/Zurich",
                "duration": "PT1H", "recurrenceRule": {"frequency": "weekly", "until": "2026-11-16T12:00:00"},
                "recurrenceOverrides": {
                    "2026-10-26T12:00:00": {"start": "2026-10-27T13:30:00", "title": "Late lunch"},
                    "2026-11-02T12:00:00": {"excluded": true},
                    "2026-11-09T12:00:00": {"status": "cancelled"},
                    "2026-11-12T12:00:00": {}}""",
            )

        val expected =
            workFile(
                ZURICH,
                """
                BEGIN:VEVENT
                UID:lunch
                DTSTAMP:20261224T093000Z
                DTSTART;TZID=Europe/Zurich:20261019T120000
                DURATION:PT1H
                RRULE:FREQ=WEEKLY;UNTIL=20261116T110000Z
                EXDATE;TZID=Europe/Zurich:20261102T120000
                RDATE;TZID=Europe/Zurich:20261112T120000
                SUMMARY:Team lunch
                END:VEVENT
                BEGIN:VEVENT
                UID:lunch
                DTSTAMP:20261224T093000Z
                RECURRENCE-ID;TZID=Europe/Zurich:20261026T120000
                DTSTART;TZID=Europe/Zurich:20261027T133000
                DURATION:PT1H
                SUMMARY:Late lunch
                END:VEVENT
                BEGIN:VEVENT
                UID:lunch
                DTSTAMP:20261224T093000Z
                RECURRENCE-ID;TZID=Europe/Zurich:20261109T120000
                DTSTART;TZID=Europe/Zurich:20261109T120000
                DURATION:PT1H
                SUMMARY:Team lunch
                STATUS:CANCELLED
                END:VEVENT
                """,
            )
        assertEquals(expected, fileOf(series))
    }

    @Test
    fun anAllDaySeries() {
        val birthday =
            eventOf(
                """"uid": "birthday", "title": "Nina 🎂", "start": "2026-02-28T00:00:00", "showWithoutTime": true,
                "duration": "P1D", "freeBusyStatus": "free",
                "recurrenceRule": {"frequency": "yearly", "until": "2030-02-28T00:00:00"},
                "recurrenceOverrides": {"2028-02-28T00:00:00": {"start": "2028-02-29T00:00:00"},
                    "2029-02-28T00:00:00": {"excluded": true}}""",
            )

        val expected =
            workFile(
                """
                BEGIN:VEVENT
                UID:birthday
                DTSTAMP:20261224T093000Z
                DTSTART;VALUE=DATE:20260228
                DURATION:P1D
                RRULE:FREQ=YEARLY;UNTIL=20300228
                EXDATE;VALUE=DATE:20290228
                SUMMARY:Nina 🎂
                TRANSP:TRANSPARENT
                END:VEVENT
                BEGIN:VEVENT
                UID:birthday
                DTSTAMP:20261224T093000Z
                RECURRENCE-ID;VALUE=DATE:20280228
                DTSTART;VALUE=DATE:20280229
                DURATION:P1D
                SUMMARY:Nina 🎂
                TRANSP:TRANSPARENT
                END:VEVENT
                """,
            )
        assertEquals(expected, fileOf(birthday))
    }

    @Test
    fun aCalendarWithoutEventsIsStillAFile() {
        assertEquals(workFile().replace("\r\n\r\n", "\r\n"), fileOf())
    }

    @Test
    fun aColorThatIsNoneIsLeftOut() {
        val file = fileOf(calendar = calendarOf(""""name": "A;B", "color": "red\r\nX-EVIL:1""""))

        assertEquals(
            listOf("NAME:A\\;B", "X-WR-CALNAME:A\\;B", "END:VCALENDAR"),
            file.unfolded().drop(3),
        )
    }
}
