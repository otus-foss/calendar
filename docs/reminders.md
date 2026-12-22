# Reminders and background work

Calendar reminds with alarms on the device, so reminders fire offline and with the app closed. The
logic is plain Kotlin in `feature/reminders/domain`; `androidApp` has the alarms, notifications,
receivers, and workers. iOS has no reminders yet.

Nothing reminds until the pieces in [Connecting](#connecting) are in place.

## What reminds

`EventRepository.reminders` lists what is due or comes due in the next seven days:

- Events of shown calendars. The repository already leaves out declined and called-off ones, and an
  event that still awaits an answer is skipped.
- Events that are not over. An event that takes no time counts as 15 minutes long.
- One per event and time across accounts. An occurrence carries no `uid`, so copies are recognized by
  what a notification would say: title, time, and place.
- Whole days count on the calendar: "1 day before" keeps its clock time when the clocks change, and a
  whole-day event counts from midnight on the device's clock.

A reminder can come at most 28 days before its event and still be planned in time.

## When it runs

`Reminders.check` shows what is due, takes back what no longer holds, and sets the next alarms. It is
safe to run at any time, and runs never overlap. It runs:

- after every change of events, calendars, or the time zone while the app's process lives;
- when an alarm goes off;
- after a restart, an app update, a change of the time or zone, or of the exact alarm permission;
- after each background sync, and when the app comes to the front.

An alarm carries nothing. It only asks for another run, which reads the events again, so the alarm of
a moved or deleted event shows nothing wrong. At most 64 alarms are set at once (Android allows 500),
one of them a week ahead. The last one to fire plans the ones after it.

Alarms use `setExactAndAllowWhileIdle` (`USE_EXACT_ALARM`, and `SCHEDULE_EXACT_ALARM` up to
Android 12L). Where exact alarms are not allowed, they are inexact and may come late. In Doze, Android
limits how often an app's alarms fire, so reminders a few minutes apart can arrive together.

## Notifications

One channel, "Reminders", of high importance. A notification shows the title, the time, and the
place; it opens the event, and goes when the event ends. On a locked screen the device's setting
decides whether it shows in full or only as "Reminder".

`ShownReminders` notes what was shown in the sealed `reminders` store until the event is over, so
nothing shows twice and a cleared notification stays away. Removing an account forgets its entries.
Nothing is noted while notifications are off, so a reminder still shows once they are allowed.

## Permission

It is asked for in the first run, and once more when the user first saves an event with a reminder:
`AskingEventRepository` wraps the event repository and tells `NotificationAccess`, which the activity
watches. `NotificationAccess.off` is true while reminders cannot show.

## Background work

| Worker | When | Does |
| --- | --- | --- |
| `SendChangesWorker` | a minute after the app leaves the screen, once there is a network | sends the changes that wait, and tries again while some do |
| `CalendarSyncWorker` | every four hours with a network | syncs, then runs the reminders |

## Connecting

Storage, the event repository, and the Settings page are separate work. Join them like this:

1. In `CalendarServices`, give `sources` a default that returns
   `ReminderSources(events, devices.sync, devices::sendWaiting)`. `events` is the `EventRepository`
   and `devices` is the `DeviceCalendars`.
2. Hand screens `AskingEventRepository(events, notifications::ask)`, so saving a reminder asks for
   the permission.
3. In Settings, give the Reminder row "Notifications are off" while `services.notifications.off` is
   true.

The repository must keep these promises:

- `occurrences` emits nothing before the device's copy is read. An early empty list would cancel the
  alarms and remove the notifications on screen.
- It emits again when only an event's reminders change.
- `event` is cheap. It is called once for every occurrence of the next five weeks.

## Not covered

- Snoozing.
- A timed event in the hour that repeats when the clocks go back is taken as the earlier one, since an
  occurrence holds clock times only.
- Force-stopping the app drops its alarms and workers until it is opened again, as on any Android app.
