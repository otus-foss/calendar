# Reminders and background work

Calendar reminds with alarms on the device, so reminders fire offline and with the app closed. The
logic is plain Kotlin in `feature/reminders/domain`; `androidApp` has the alarms, notifications,
receivers, and workers. iOS has no reminders yet.

## What reminds

`EventRepository.reminders` lists what is due or comes due in the next seven days:

- Events of shown calendars. The repository already leaves out called-off ones. An event that still
  awaits an answer is skipped, and so is a declined one, which the views show.
- Events that are not over. An event that takes no time counts as 15 minutes long.
- Alerts nobody has dismissed. An alert dismissed on any device (`acknowledged`) stays quiet for every
  time it was due by then.
- One notification per event and start time across accounts. Copies of an event share its `uid`; where a
  server gives none, each key is an event of its own.
- Whole days count on the calendar: "1 day before" keeps its clock time when the clocks change, and a
  whole-day event counts from midnight on the device's clock. A lead written in hours, such as
  `-PT24H`, is that long before the start.

A reminder can come at most 28 days before its event and still be planned in time.

## When it runs

`Reminders.check` shows what is due, takes back what no longer holds, and sets the next alarms. It is
safe to run at any time, and runs never overlap. It does nothing while the device could not read
all it keeps, as with a locked database: an event that is missing then may only be unread, so its
notification and alarm stay. It runs:

- after every change of events, calendars, or the time zone while the app's process lives;
- when an alarm goes off;
- after a restart, an app update, a change of the time or zone, or of the exact alarm permission;
- after each background sync, and when the app comes to the front.

Only a reminder the device knew before it came due sounds, and one that came due while an account's
first sync still brought its events. One that was past before the device knew its event, as when a 14:00 event is saved at 13:50 with a reminder 15 minutes before, or right after
signing in, is noted as shown without a notification. With no check before, nothing in the past
sounds. A phone that was off at the time still shows the reminder once it starts, while the event
runs. Each check notes the reminders still to come, also while notifications are off, so one that
came due while they were off still shows.

An alarm carries nothing. It only asks for another run, which reads the events again, so the alarm of
a moved or deleted event shows nothing wrong. At most 64 alarms are set at once (Android allows 500),
one of them a week ahead. The last one to fire plans the ones after it.

Alarms use `setExactAndAllowWhileIdle` (`USE_EXACT_ALARM`, and `SCHEDULE_EXACT_ALARM` up to
Android 12L). Where exact alarms are not allowed, they are inexact and may come late. In Doze, Android
limits how often an app's alarms fire, so reminders a few minutes apart can arrive together.

## Notifications

At most 20 reminders show at once, the latest due first, because Android drops what an app posts
past its own limit without an error. One without room is not noted as shown, so it shows at a later
check once there is room.

One channel, "Reminders", of high importance. A notification shows the title, the time, and the
place; it opens the event, and goes when the event ends. On a locked screen the device's setting
decides whether it shows in full or only as "Reminder".

`ShownReminders` notes what was shown in the sealed `reminders` store until a week after the event
ends, so nothing shows twice, also when the end is moved later, and a cleared notification stays
away. Removing an account forgets its entries.
Nothing is noted while notifications are off, so a reminder still shows once they are allowed.

## Permission

It is asked for in the first run, and once more when the user first saves an event with a reminder:
`AskingEventRepository` wraps the event repository and tells `NotificationAccess`, which the activity
watches. `NotificationAccess.off` is true while reminders cannot show.

## Background work

| Worker | When | Does |
| --- | --- | --- |
| `SendChangesWorker` | once there is a network, after a send left changes waiting; also a minute after the app leaves the screen while some wait | sends them, and tries again while some do |
| `CalendarSyncWorker` | every four hours, also offline | syncs when it can, then runs the reminders |

A new wake never waits out a failing run's backoff: `UniqueRun`, copied from Mail, replaces the
waiting run with one at the earlier of both times, and follows a running one.

On Android 12 and 12L, turning off "Alarms & reminders" stops the app and cancels its exact alarms
without a broadcast. The next `CalendarSyncWorker` run sets them again, inexact, which is why it
runs without a network too.

## What it is connected to

`CalendarServices` gives reminders and workers its events, its sync, the queue, and whether all the
device keeps was read, as `ReminderSources`. Its `events` are an `AskingEventRepository`, so saving a reminder asks for the
permission. The Reminder row in Settings reads "Notifications are off" while
`services.notifications.off` is true, which on iOS is always.

Reminders rely on four promises of `EventRepository`:

- `occurrences` and `remindedOccurrences` emit nothing before the device's copy is read. An early
  empty list would cancel the alarms and remove the notifications on screen.
- Both emit again when only an event's reminders change.
- During a first sync, the events of the days it looks at come together. See
  [the first reading](storage.md#the-first-reading).
- `remindedOccurrences` gives the reminders of all listed occurrences from one reading. A check covers five
  weeks, so it never asks for each occurrence on its own.

## Not covered

- Snoozing.
- A timed event in the hour that repeats when the clocks go back is taken as the earlier one, since an
  occurrence holds clock times only.
- Force-stopping the app drops its alarms and workers until it is opened again, as on any Android app.
