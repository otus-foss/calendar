# Importing calendars

Calendars has a button that imports `.ics` files, one or several at once, and the `.zip` Google exports.
Calendar also opens `.ics` files from other apps. Both lead to the same sheet, which lists each calendar
in the files with a place for it: a new calendar, an existing one, or "Don't import". The code is in
`feature/imports`.

The import stays with the account the sheet opened for. When a sync takes that account or a picked calendar
away while the sheet is open, its row says "None" and Import waits for another choice. Without an account, a file's
row opens the choice of account too.

An account without calendars takes an import too, as long as the user may create calendars in it.
`CalendarRepository.accounts` lists it once its login was read. Lists of calendars leave it out with
`withCalendars`.

## How a file is read

- `readCalendarFile` splits a file on the device into its events, by `UID`. This gives the sheet its names
  and counts, and nothing leaves the device until the user taps Import.
- A moved date whose series is not in the file becomes an event of its own, because servers take only one
  such date per calendar.
- Tasks and other entries that are not events are left out. A file may have up to 64 MB.
- An event whose `uid` the account already has counts as "already here" and is not sent again.

## How it is saved

`JmapCalendarImporter` needs the server. It sends parts of at most 100 events: upload the part, have the
server read it with `CalendarEvent/parse`, and save the answer with `CalendarEvent/set`. A new calendar is
made once the first part was read. Nobody in the events gets a message, and the calendar's default
reminders are not added.

A part the server fails on is passed over, and the toast says how many events could not be imported. If
the connection ends, what was saved stays. Importing the file again adds only the rest.

Stalwart refuses events with more than 20 guests. Those count as not imported.

## Platforms

| | Picking | Opening from another app |
| --- | --- | --- |
| Android | `AndroidCalendarFiles`, the system's file picker | `CalendarFileActivity`, which takes only `content:` addresses |
| iOS | `IosCalendarFiles`, the document picker | `onOpenURL` in `iOSApp.swift` |
