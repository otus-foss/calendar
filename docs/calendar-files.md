# Calendar files

Calendar imports calendars from files and exports them to files.

## Importing

Import in the bar of the Calendars page takes `.ics` files, one or several at once, and the `.zip` Google
exports. While the accounts hold no calendar, the page has an "Import calendars" button in its middle instead.
Calendar also opens `.ics` files from other apps. Both lead to the same sheet, which lists each calendar
in the files with a place for it: a new calendar, an existing one, or "Don't import". The code is in
`feature/imports`.

The import stays with the account the sheet opened for. When a sync takes that account or a picked calendar
away while the sheet is open, or the right to make the new calendar the user picked, its row says "None" and
Import waits for another choice. Without an account, a file's row opens the choice of account too.

When files are opened one after another, the one opened last wins, and a slower, earlier one is ignored.

An account without calendars takes an import too, as long as the user may create calendars in it.
`CalendarRepository.accounts` lists it once its login was read. Lists of calendars leave it out with
`withCalendars`.

### How a file is read

- `readCalendarFile` splits a file on the device into its events, by `UID`. This gives the sheet its names
  and counts, and nothing leaves the device until the user taps Import.
- A moved date whose series is not in the file becomes an event of its own, because servers take only one
  such date per calendar.
- A file that is cut off, or ends a component it did not begin, is not read, and neither is an entry of an
  archive that does not match its checksum.
- A new calendar keeps the color the file gives it, from `COLOR` or Apple's `X-APPLE-CALENDAR-COLOR`. Without
  one, it gets the color the user's calendars use least.
- Tasks and other entries that are not events are left out.
- The files of one import may have up to 64 MB together, and the calendar files in its archives may unpack to
  16 MB together. A file beyond that counts as unreadable.
- An event whose `uid` the account already has counts as "already here" and is not sent again.

### How an import is saved

`JmapCalendarImporter` needs the server. It first leaves out what the account has by then, after a sync when
the device had not read all events. It sends parts of at most 100 events, smaller ones when the server takes
no upload that large: upload the part, have the server read it with `CalendarEvent/parse`, and save the answer
with `CalendarEvent/set`. A new calendar is made once the first part was read. Nobody in the events gets a
message, and the calendar's default reminders are not added.

An event that names no organizer, or the user as its organizer, comes without its guests. The server would
otherwise mail them at the next change, although the file alone says who they are.

An event the server refuses for its `uid` counts as "already here" only when a sync then shows it.

Events show while the import runs. It syncs after the first part and each time the number of saved events
has doubled, beside the import, and once more at the end. A sync that fails changes nothing about the import.

A part the server fails on is passed over, and the toast says how many events could not be imported. If
the connection ends, what was saved stays. Importing the file again adds only the rest.

Stalwart refuses events with more than 20 guests. Those count as not imported.

## Exporting

Export in the same bar opens a sheet with every calendar ticked. Both words show only where they can work:
Import needs an account that takes events and a file picker, Export a calendar and a save dialog. Without New
calendar, the first of them is the bar's main button.

`ExportState.export` takes the calendars to export, makes the file, and opens the system's save dialog. An
export asked for while another is under way waits for that one's dialog. One calendar becomes an `.ics` file
named after it. Several become `Otus calendars.zip` with one `.ics` file each, which the import reads again. A
calendar the user may only read can be exported too. The code is in `feature/exports`.

`DeviceCalendarExporter` works offline, from the device's copy with the waiting changes over it. It makes no
file when a calendar is gone or when the account's events were never read completely, which
`DeviceCalendars.wholeCopyOf` checks. The toast then says that the export failed.

### What is in a file

- `calendarFileText` writes iCalendar (RFC 5545 and 7986) and maps JSCalendar to it as the
  [IETF draft](https://datatracker.ietf.org/doc/draft-ietf-calext-jscalendar-icalendar/) does. A series is one
  event with its rule, and each changed date follows it.
- Text from an event passes through `CalendarText`, which escapes it, takes out control characters, and folds
  lines at 75 bytes. No text can start a line of its own.
- Each time zone is written out from the device's own zone data. A zone the device does not know keeps its
  name.
- The calendar's default reminders are written into the events that use them.
- The organizer and each guest carry `SCHEDULE-AGENT=NONE`, and the file has no `METHOD`, so a server that
  imports it sends nobody an invitation.
- What iCalendar has no place for is left out: attachments that only the server holds, guests without an
  address, snoozed reminders, and properties the app does not know.

## Platforms

| | Picking | Opening from another app | Saving |
| --- | --- | --- | --- |
| Android | `AndroidCalendarFiles`, the system's file picker | `CalendarFileActivity`, which takes only `content:` addresses | `AndroidCalendarSaver`, the system's save dialog |
| iOS | `IosCalendarFiles`, the document picker | `onOpenURL` in `iOSApp.swift` | `IosCalendarSaver`, the document picker |
