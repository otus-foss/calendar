# Calendar storage and sync

Calendar keeps a copy of each login's calendars and events on the device, so views show before the
server answers and work offline. A change shows at once, is saved in a queue, and goes to the
server when it can. The model is Mail's [storage](https://github.com/otus-foss/mail/blob/main/docs/storage.md);
[ADR 0022](https://github.com/otus-foss/core/blob/main/docs/decisions/0022-calendar-client.md)
records why Calendar owns its own.

## Where it lives

| Package | Holds |
| --- | --- |
| `core/cache` | `CalendarCache`: server objects and named values, in SQLite |
| `core/storage` | `DeviceStore` and `StoreSpec`: typed values in a sealed `StringMapStore` |
| `core/sync/data` | `DeviceCalendars`: sync, the change queue, and `StoredEvents` |
| `core/calendars/data` | `StoredCalendarRepository` |
| `core/settings/data` | `StoredSettingsRepository` |

`app` makes one `DeviceCalendars` per process and registers it as a `LoginLifecycle`. A second
one would send held changes early and write over the first one's queue.

On iOS the list of logins, the device stores, and the settings are files in
`Application Support/stores`, and the database is in `Application Support/cache`. Both folders stay
out of backups, and their files are readable only after the first unlock. Only plain choices, such
as the theme and whether the first run is done, stay in user defaults.

## The cache

`SqlCalendarCache` uses the SQLDelight database `CalendarDatabase`, and each `write {}` is one
transaction.

| Table | Key | Holds |
| --- | --- | --- |
| `cached_object` | login, kind, account, id | One `Calendar` or `CalendarEvent` as the server's JSON |
| `cached_value` | login, name | One named text value |

The named values of a login are `accounts` (its accounts with their names, access, and addresses),
`synced` (set once a sync of the login has finished), `eventState:<accountId>` (the
`CalendarEvent` state the events were read at), and `firstRead:<accountId>` in its place while the
[first reading](#the-first-reading) of the account goes on. Calendars have no saved state: every sync reads
them all, since there are few.

A login reaches its own account and those other users share with it. Ids repeat between accounts,
so every object is kept by account too.

## Device stores

| Store | Holds | Written |
| --- | --- | --- |
| `changes` | The waiting changes, by login | at once (`commit`) |
| `event_names` | The device id of each event made here, by login, account, and server id | at once (`commit`) |
| `mail_invitations` | The invitations that are only in a mail, and the `uid`s that were in a calendar, by login and account | at once (`commit`) |
| `people` | Each login's contacts and directory entries, for the people search | soon after (`apply`) |
| `refusals` | What kind of change was refused, while the user has not been told | at once (`commit`) |
| `refused_forms` | What was typed for a refused event, until the user has dealt with it | at once (`commit`) |
| `removals` | The logins whose removal is under way, which the next start finishes | at once (`commit`) |

An event made on this device gets a `device:` id. The server later gives it another, and the name
store keeps the first one as its key, also after the cache is lost. A JMAP id holds no colon, so
the two cannot clash. A calendar made here keeps no device id: once the server names it, its key
is the server's, and changes that wait for it are moved to that id.

The people search answers from `people` at once. A login is read again in the background when its
copy is more than five minutes old, and removing the login removes its entries. Busy times for
`AvailabilitySource` are not saved; they are kept in memory for a minute.

`StoredSettingsRepository` keeps the view, the default calendar, and the reminder in the
`StringMapStore` it is given. They are not secret.

## What is sealed

`SealedCalendarCache` seals every object's JSON and every named value with Core's `TextCipher`,
tied to its login, account, kind, and id, so a row copied over another does not open. Login ids,
account ids, kinds, and object ids stay readable, because the database finds rows by them. The
device stores must be `SealedMapStore`s: a waiting change and a refused form carry event text. Calendar
sealed them from the start, so they pass `adoptsUnsealed = false` and building them loads no key.

A text that does not open reads as missing. A missing event state means the next sync reads that
account in full. So that no event stays missing, an account loses its state when one of its event
rows no longer opens or reads, or when its events are kept but the account list does not name it.
When the cache cannot be read at all, as while the database is locked, the login counts as unread.
So does a login whose account list or one of whose calendars no longer opens. An account missing from
an unread login is not gone: `CalendarRepository.removed` is true only once the login was read in full
without it.
The next sync reads its kept copy again before it asks the server, so its events come back offline
too. If the copy still cannot be read, that sync reads the login in full, whatever states are saved.
Saved logins that cannot be listed are listed again by the next sync in the same way. Until
everything was read, `DeviceCalendars.isAllRead` is false.

## Memory

The device's copy is read once, when `DeviceCalendars` is made; a sync reads again only what could
not be read then. Everything is in one immutable state, and `StoredEvents.events` is a map of every event by key with the waiting changes
laid over it. With no change waiting it is the server's map itself, so it is not rebuilt. A change
of the state is saved first and shown after, and the two cannot be split by a canceled caller.

## Events on screen

`StoredEventRepository` and `StoredEventSearch` in `core/events/data` turn that map into what screens
show. `EventReading` is the one place that reads a stored object. Each event's day span and search
words are kept in memory and made again only when the event changes, so a month expands just the
events that can touch it. The search words are first made when the search opens, and a closed search
does not follow changes.

- A change of an event's reminders alone is emitted, although an `Occurrence` does not carry them.
- The device's zone is checked every five seconds.
- An edit can give an occurrence a new key, as when a series moves or splits. `event` follows every
  key an edit replaced while the app runs, through later edits too. When one of them is refused, it
  shows where the one before took the occurrence. These edits are saved with the open pages, so the next
  process follows them too.

## Sync

A sync, a send, and each change to the state run on `Dispatchers.Default`, not on the caller's
thread: they parse the server's answers and build maps of every event.

The app syncs each time it comes on screen, every 30 seconds while it stays there, and once a login
has been saved. The problem of a sync stays in `CalendarSync.status` until the next one ends, so its
notice goes soon after the connection is back. A background job syncs a few times a day; see
[reminders](reminders.md).

`CalendarSync.refresh` runs one sync at a time. Calls made while one runs share the next one.
Logins run side by side. For each login:

1. Send the changes that wait (see below).
2. Take the accounts with calendars from the session. What belonged to an account that is gone is
   removed.
3. For each account, in one request: `Calendar/get`, `ParticipantIdentity/get`, and
   `CalendarEvent/changes` from the saved state with the changed events. A server that allows fewer
   than seven calls in a request gets the calls for mails (step 5) in a second one.
4. Apply each page of changes together with its new state in one cache write.
5. Look for invitations in the mails of the login's own account (see below).
6. Mark the login synced when its own account was read.

An account is read in full when:

- there is no saved state;
- `CalendarEvent/changes` fails with a lasting error (Stalwart answers a state it does not know
  with `invalidArguments`), or `serverPartialFail`;
- the server says there are more changes but does not move the state, or does not end after 1,000 pages;
- the changes are too large for one answer;
- it is another user's account and the calendars the user may read in it changed, because sharing
  a calendar changes no event. A new calendar list, from a sync or from the answer to a calendar
  change, clears the saved state in the same write. Until the full read succeeds, the app hides the
  account's events that are in no readable calendar;
- a kept event row no longer opens or reads;
- the device's copy of the login could not be read.

An account the device has no event of is read in parts instead, see [the first reading](#the-first-reading).

A full read asks for all ids in pages of `CalendarEvent/query` until a page is empty, then fetches
them in groups of at most 256 and replaces the account's events in one write. If events change
between two pages, or the server ignores `position`, it starts over, three times at most. After
that it keeps what it saw, removes nothing, and saves no state. Events too large for one answer are asked
for in halves, here and in the first reading.

### The first reading

`FirstReading` saves and shows events as they come, so a new login does not wait for all of them, and a
lost connection or a stopped app costs only the request it interrupts.

1. One request asks for the event state, for the ids of the events from two weeks ago to 37 days ahead
   (`CalendarEvent/query` with `after` and `before`), and for the first page of all ids.
2. The near events are fetched and saved in one write, together with the state as `firstRead`. The open
   page then has all its events at once. A reminder check finds every event it needs too: it takes a
   reminder from before the last check for past, so it would miss one whose event came later.
3. The other ids are listed, and what is missing is fetched and saved in groups of at most 256. They
   show once they are as many as the events already there, and at the end or when the reading stops.
   Whoever follows the events, such as the search for invitations, goes through all of them each time,
   so showing every group would cost far more than the reading.
4. At the end what the server no longer lists goes, and the state is saved as `eventState`. That is also
   what tells a whole copy from a part of one: an export, for example, waits for it.

The state is older than every event that was read after it. So whatever changes meanwhile, also while the
app is stopped, is in `CalendarEvent/changes` since that state. A sync that finds `firstRead` applies those
changes first, then lists the ids again and fetches the ones it lacks. An event that has not come yet is
never taken for deleted, because only step 4 compares the events with the ids. It does so only when nothing
changed between the pages and the ids were read at the very state the events are up to date with. The
changes alone would not do: RFC 8620 lets a server leave out an event that was made and deleted since the
state. If the account changed meanwhile, the changes are applied and the ids listed again, three times at
most. The next sync goes on from there.

The account is read in full at once when the server cannot filter by date or names only some of the near
events, or when it forgot the `firstRead` state. A local change waits in the queue until the login's sync
is over, as in every sync.

An account shared or unshared since the last run shows in the same run: the server's answer says
that the session changed, and the login is read once more.

### Invitations in mail

`MailReading` finds the [invitations that are only in a mail](invitations.md#invitations-that-are-only-in-a-mail).
It runs for the login's own account, when that has mail and `urn:ietf:params:jmap:calendars:parse`.
An account another user shares is never the login's own, also when the login has no calendar account
of its own.

- The request of step 3 also has `Email/changes` from the saved state, with `Email/get` for the new
  mails. A round without new mail costs nothing more.
- Without a saved state, it has `Email/query` instead: the newest 250 mails with a file that arrived in
  the last 90 days, page by page when the server gives fewer per call. The same is read when more mails
  changed than fit in one page of 256, or when the server cannot say what changed.
- `Email/get` names the id, the mailboxes, From, the time it arrived, and the blob id, type, and size
  of each file. It never asks for the subject, the preview, or the text.
- Only a new mail with a calendar file, or a move of a mail that is kept, needs further requests:
  `Mailbox/get` for the roles and `CalendarEvent/parse` for the file. A file over 256 KB is left to Mail.
- At most 500 mails are kept for an account. Those whose events ended go.
- A login that may not read mail, or a server that fails, changes nothing for the calendars, and no
  problem shows. A file the server cannot read is passed over.

## The change queue

A waiting change has an id, its account, the object it changes, what it does, and whether it is
held. It stores a JMAP patch (RFC 8620, section 5.3), not a whole event. Only a create carries an
object. Event changes are made with `StoredEvents.save` or `hold`:

```kotlin
calendars.events.save {
    val series = create(calendar, newSeries)
    patch(oldSeries, endBefore)
}
```

The changes of one block show together and are sent in order: each needs the one before it. So put
what destroys last. A move into another account is a create there under the same `uid` and then a
destroy here, which may be on another login. `notify = true` sends `sendSchedulingMessages`.
"This and future events" tells the guests whatever changed, a reminder included: their series ends
and one with a new `uid` starts. Only an organizer's split does.

Changes of one object go out in the order they were made, one sender per login at a time. The queue
is saved by login with each change's place in it, so the order holds across accounts after a restart. After a
change is accepted, the object is read back and replaces the change in
one step, so nothing flickers.

### Deletes and guests that others changed

A delete of one event reads it again before it goes out. When the event repeats by then, the delete is
refused, since nobody was asked about a series. It goes out with `ifInState`.

A change to a participant, such as an answer, remembers the address behind the participant's key
(`people`). When the key names someone else by then, the change is refused. Otherwise it goes out with
`ifInState`.

### Dates that others changed

A change that writes to single dates of a series, or moves the series, remembers what the dates
changed when it was made (`datesBefore`). Before it goes out, the event is read again, and the two are
compared:

- a date that somebody cancelled meanwhile stays cancelled, and so does one the series no longer has,
  as after somebody ended the series before it. A change that was only about such dates is refused;
- a date that somebody changed keeps what this change says nothing of. What both changed is as this
  change wants it, and a deletion always counts;
- a series is not moved while it has a date that the device did not know, or one that reads otherwise
  than it did, since the move writes every date anew. Answers do not count, as a move asks everyone
  again. The change is refused.

The patch then goes out with `ifInState`. When another change came in between, it waits for the next run.
Patches that name no date, no participant and no end of a series carry no state: what they set replaces
what others set.

### Splits of a series that others changed

"This and future events" remembers which occurrence it starts at and what the user changed
(`SplitSource`). The new series goes out after the earlier changes of the old one. Right before that, the
old series is read and split again:

- a date that somebody cancelled stays cancelled, and one that somebody changed keeps that in the new
  series, except for what the split itself changed;
- the split is refused, before any guest hears of it, when the old series is gone or no longer has that
  occurrence, or when its account is. So is one that makes a cancelled date an event of its own;
- when the earlier dates were all cancelled meanwhile, the new series takes all that is left, and the
  old one is destroyed. "Delete this and future events" destroys it too;
- while the old series cannot be read, the split waits, however often that fails. The login's other changes
  go on.

In one account, the new series goes out with `ifInState`. The patch that ends the old series, also the one
of "delete this and future events", takes out every date the series has by then. Such a deletion is
refused when the series no longer has the occurrence.

A change made while the end of a series was held, and written from the series as that end left it,
would end it again. Undoing the end refuses that change.

What others change after the new series was made, and before the old one ends, does not reach the new one.
That is the time between two requests, or longer if the connection is lost right there.

### Moves of an event that others changed

A move into another account remembers where the event was and what the move changes (`MoveSource`). The
copy goes out after the earlier changes of the original. Right before that, the original is read, and the
copy is made from it, so what others changed or cancelled comes along. The move is refused when the
original is gone or a single event repeats by then, and it waits while the original cannot be read. The
delete remembers what the copy was made from. When the original reads differently by then, it stays, the
copy is deleted again, and the move counts as refused, so nothing others wrote is lost. Before the copy
is created, the other account is asked what it has under the `uid`, so that an older copy there is never
taken for the new one after a lost reply.

A new calendar shows at once but takes no events until the server has it.

`save` and `HeldChange.send` return what became of the change, and their caller tells the user.
A change refused with nobody waiting for it, such as during a sync, is in
`DeviceCalendars.refusals`. `ChangeToasts` collects it while the app is on screen. The kind is read
from what the change does, so a refusal is counted once with what depended on it.

The event form is the exception. Its text goes with the change (`WaitingChange.form`), and a refusal
moves it to `DeviceCalendars.refusedForms`, whoever waits for the change. `EventSaving` offers it
again with a toast, also after a restart, until the user opens the form or puts the toast away.
Removing the login drops its forms.

### The default calendar

`DefaultCalendarPick` saves a pick on the device at once and sends it as its account's default.
Until the server answers, the settings keep the choices before it (`earlierDefaults`), the last
confirmed one first. A server says nothing when it cannot set a default, so the calendars read back
tell. When they cannot be read, the pick waits and is sent again. A refusal, also one that comes
after a restart, goes back to one of them. It
follows `UserCalendar.defaultWaits` for the late answers, since a `RefusedChange` names no calendar.
Picks of one account go out in the order they were made, so one that fails cannot overtake a later one.

### Holds

`hold` returns a `HeldChange`. The change shows but does not leave the device. `send` lets it go,
and `undo` takes it back, then sends what waited behind it. A sync never sends a held change. A held
change still waiting when the app starts again is let go then. Later changes of the same event
wait behind it.

With a change that is undone or refused go those that cannot stand alone, such as a change of an
event whose create is taken back. The others stay, and are made to fit the event they now apply to.
A patch path into a map that only the change taken back had made, such as `recurrenceOverrides`,
sets the whole map instead. A path further down, into an entry that is not there, is dropped, as is
the removal of one.

## What happens when something fails

| Failure | A waiting change | Sync |
| --- | --- | --- |
| No network, timeout, captive portal | Stays; retried | `Offline` |
| Wrong or unreadable password | Stays until a later run | `SignIn` |
| HTTP 403 | Stays until a later run | `Server` |
| `serverUnavailable`, HTTP 408, 429, 502 to 504, `rateLimit` | Stays; retried | `Server` |
| `serverFail`, `serverPartialFail`, HTTP 500, too large an answer | Passed over; dropped after three tries, unless the server took it after all. A try counts only while the login's own server takes other requests. Two in a row end the login's run | `Server` |
| Any other method error, `SetError`, HTTP 4xx, or `accountReadOnly` | Dropped; `Refused` | `Server` for a read |
| `notFound` for a destroy | Counts as saved | |
| `notFound` for an update | Dropped; the event is removed | |
| The login or its account is gone | Dropped; `Refused` | |

A change that needs a refused one is refused with it, as is every change to an event whose create
was refused. The changes that stay are fitted as above. Mail keeps a change to a read-only account;
Calendar drops it, because one login has several accounts and a read-only share must not stop the
changes of the others.

Some saves make an event to replace part of another: "this and future events" adds a series and then
ends the old one, and a move to another account adds a copy and then deletes the original. When the
last change of such a save is refused, what the others made is deleted again, and its people are
told if making it told them. What the user has changed since stays. Nothing is deleted this way where
nobody can say whether the last change was done: when a login is removed, when the account is out of
reach for good, and when an event is gone whose change got no answer.

An event made and deleted before the server has it is not sent at all: once the delete may go,
it is dropped with the create and what is between them, so its people hear nothing. A create that
went out without an answer is first looked up by its `uid`; if the server has it, the delete is sent.

When the answer to a request is lost, or the app closes between send and answer:

- an event is read before its patch or its destroy goes out again. When it already is as the change
  wants it, the change is done and not sent twice. For the end of a split series, the link to the new
  series says so, whatever others changed or linked since. For an answer to one date, the server keeps
  none that equals the series', so the change is done when the date had another answer of its own
  before and follows the series now;
- an event create is first looked up by its `uid`, so it is not made twice;
- a calendar create is first looked up by its name among calendars the account did not have;
- a patch of a calendar is sent again, which changes nothing more.

If that reading fails, the change waits, also after three tries. A server may refuse a patch that it took
before: one that removes the last override of a series has no place to go the second time.

Other failures:

- **A problem of one login** leaves the others running. The status shows the problem the user can
  do most about: `SignIn`, then `Server`, then `Offline`.
- **A login removed while it syncs**: its requests are canceled and nothing it fetched is saved.
  Its rows are deleted first. Its waiting changes and names go once its credentials are gone, so a
  removal that stops before that, as when the screen it started on closes, loses none of them. A change still waiting for it is lost, and so
  is one of another login that needs it, such as the delete of a move into the removed login, so the
  event stays where it was. The question before a removal on the Accounts page counts the login's
  waiting changes and refused forms and says that they will be lost. When the app ends in the middle
  of a removal, the next start finishes it.
- **A cache that cannot be erased** stops the removal (`LoginLifecycleException`).
- **A broken database**: after a lasting failure the cache continues in memory until the next
  start, and sync reads everything again. A locked database fails only that operation.
- **A disk that cannot save**: what came from the server still shows. A change of the user counts as
  refused and does not show, also with a connection, so the form comes back instead of an event that the
  next start would not have. What the queue could not note, such as an Undo or a change the server took,
  is saved with the next change of the state. A new event or calendar that waits is not sent until the
  queue could note that it goes out, or a restart would make it twice.

A send that leaves something waiting for the network or the server, from a change or from a sync,
calls the platform back, which queues a background job. `DeviceCalendars.sendWaiting` sends what
may go and returns true while something still waits, for that job to try again. It does not call
the platform back, so the job's own retry is the only one queued.

## Stalwart notes

Seen on Stalwart 1.2.2, and relevant to what builds on this:

- A creation id is not resolved in a later call's `update` keys, so dependent changes go one at a
  time.
- A second event with the same `uid` in one account is refused.
- An `update` with a `start` that is not a date-time is accepted and drops `start` and
  `timeZone`. Check values before queuing them.
- `isOrigin` cannot be set on create.
