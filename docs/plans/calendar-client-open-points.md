# Open points of the Calendar client

The client was built from Figma, the issues, and the design talks, with nobody to ask. This page lists
what was decided on the way. Settle a point, move what stays into [the plan](calendar-client.md), and
delete it here.

Contents: [Needs a yes or a no](#needs-a-yes-or-a-no) ·
[Different from the drawings](#different-from-the-drawings) · [How it behaves](#how-it-behaves) ·
[What Mail gets](#what-mail-gets) · [For the lead](#for-the-lead) · [Left out](#left-out) ·
[Known gaps](#known-gaps) · [Smaller decisions](#smaller-decisions)

## Needs a yes or a no

Nobody has approved these yet. The version 2 page in Figma draws the first group the way the app has it, so a yes
changes nothing there.

| Where | What | Its job |
| --- | --- | --- |
| Settings | Appearance, with Mail's Theme page | Theme, font, date format, animations |
| New calendar | An Account row, only with several accounts | Says which account gets the calendar |
| Schedule, Invitations, Calendars | "Loading events" and the like, and "Couldn't load events" with Try again | The first sync, and when it fails |
| Schedule, Invitations, Calendars | One line above the list, such as "Couldn't reach the server." | What shows may be old |
| Schedule without an account | "Connect an account in Settings to see your events." | The way out, in the words of Mail's inbox |
| Invitations | Swipe left declines | The other half of swipe right, which is approved |
| Someone else's event | The bar of the invitation page, with the answer marked | Changes an answer later |
| Event form | "Discard this event?" | Leaving a new event that has something in it |
| Deleting a whole series | A confirmation instead of Undo | It takes past events too |

Not drawn:

| Where | What | Its job |
| --- | --- | --- |
| Event form | "Discard your changes?" | Leaving an event with changes |
| Calendars, one account missing | "Open accounts" in place of "Try again" when a server refuses the sign-in | Trying again would not help |

## Different from the drawings

Parts of Core that Mail uses were kept as they are:

- A toast is as wide as its text. It is drawn as wide as the bar below it.
- Rows of the sidebar are 48 dp tall, a full touch target. The Calendar frames draw 44, the Mail frames 48.
- Rows in Settings and in the import are 63 dp tall, as the Mail frames draw them. The Calendar frames draw up to 70.
- A sign-in that failed is explained in red, as the Mail frames draw it. The Calendar frames use the text color.
- A sheet that picks search filters ends with the word "Done", as the Mail frames draw it. The Calendar frames draw a check.
- A search pill with something picked is in the accent. The Calendar frames draw it gray.

Others follow from how the app works:

- Day and 3 days open near the current hour. The drawing opens at 08:00.
- "Next free time" goes away once everyone is free, as drawn. Nobody can step on to a later time.
- On phones 360 dp wide, "New event" shows only its symbol, or the four views would not fit.
- Where the month's full name has no room beside Today, at large text or on a phone 360 dp wide, it is
  short, such as "Oct 2026". The date in the Save bar keeps its size.

## How it behaves

### Schedule

- Agenda shows only the selected day. A sideways swipe goes to the next one.
- In Month, arrows and swipes turn the month and leave the selected day. The page lists what is left
  of today and all of tomorrow.
- A third event over several days in the same week has a dot on each of its days instead of a line. In the
  open month it is one bar like the others.
- An event from midnight to the next midnight counts as one day, so it has a dot.
- The names of declined events in the open month are in `text2`. In `text3`, as on a block in Day, they reach
  a contrast of only 3.2:1 at this size.
- A day one page away slides in. A farther one shows at once.
- The chevron of Invitations and Settings goes back to Schedule, and a swipe opens the sidebar.
- The week starts by the device's region. Times always have 24 hours.
- A block is drawn at least 30 minutes tall, so a short event can be read and tapped.
- An event over three days shows no title on its middle day in Day and 3 days.
- Opening search closes an open month. The page under the search is not dimmed.
- The app asks the servers every 30 seconds while it is on screen, as Mail does.

### Events

- All day turns the default reminder off. Turning it off again gives 09:00 to 09:30.
- A new event after 23:00 starts at 23:30.
- An event past midnight that lasts longer than 12 hours shows both dates. A row in a list shows the
  hours of its own day, so the day after "12:00 to 09:30" reads 00:00 to 09:30.
- Save is off when no calendar can be written to, without saying why.
- An event moves only to another calendar of its account. Moving a meeting between accounts would need a
  new invitation to everyone.
- After a changed rule, reminder, or calendar, "Only this event" is missing, because it cannot apply to
  one event. With a changed reminder this is a limit of Stalwart.
- "All events" moves every date of the series along. For rules whose days cannot move, such as the last
  Friday, it keeps the dates.
- A series that ends after a number of events keeps that number, but one case ends on a date instead:
  moving it off a day that some months lack, such as the 31st. Six events can then become ten.
- Changing your own reminder on someone else's series applies to all its events, without asking.
- Undo holds a change back for as long as the toast shows, and up to 6 seconds after leaving the app. A
  held change is not on the server yet.
- When the server refuses a save, a toast stays with Edit, which opens the form again.

### Invitations and people

- An answer to a series asks "Only this event" or "All events", as Delete does. A swipe on the
  Invitations list does not ask: it answers the whole series. Once the series has an answer, a date that
  moved, or that was answered by itself, takes the swipe alone.
- A pending invitation does not block your time. Declined events stay dim, unless Settings hides them.
  Cancelled ones and series declined altogether are hidden.
- The list and its number cover every account, whichever one the sidebar shows.
- An invitation that has ended leaves the list within a minute.
- An invitation that is only in a mail, as from a stranger, is in the list and on no day. Its answer is
  for all of its dates, without the question. It counts only when its sender is the organizer.
- Next free time is the closest free slot between 08:00 and 18:00, up to two weeks ahead.
- "Also at this time" lists what keeps the user busy, and invitations that await an answer.
- Whole-day events and timed ones do not count as a clash. In Availability the user's own whole-day
  events do not block a timed meeting. Other people's do, because servers do not say which they are.
- Stalwart tells nothing about other people's time unless they allow it, so it often reads "unknown".
- Send stays off, without a reason, while "To" holds text that is no address.
- People have initials, not their contact photos.

### Search

- It looks through what is on the device, in the calendars that show. A series is one row. The Date pill
  reaches five years ahead.
- Results open at today, with the past above.
- ✕ clears the text first and then the filters, and keeps the cursor in the field. It shows only when
  there is something to clear, and never closes the search.

### Settings and reminders

- With one account there is no switcher, no account name in the sidebar, and no heading in Calendars.
- The default calendar is saved on the server for its account, and on the device for the app.
- A new calendar gets the color that the user's calendars use least.
- A read-only calendar has dimmed rows, without a reason.
- Removing an account drops its changes that were not sent yet.
- Reminders ring for shown calendars only, and once for an event that is in two accounts.
- "1 day before" is the same time on the day before, also when the clocks change.
- On a locked screen that hides content, a notification reads only "Reminder".
- A new event follows the app's reminder setting, not the calendar's own default.

## What Mail gets

Mail uses the same parts, so some of its recorded pictures change:

- A row that waits for another setting is dimmed as a whole. Before, only its symbol was.
- Long values, search queries, page titles, and people's names fade out. Before, they ended in "…" or
  were cut.
- On the Theme page, a swipe on the phone scrolls once the phone cannot grow or shrink any further. In
  landscape the phone fills the screen, and nothing under it could be reached.
- While the theme follows the device, the Theme row says "System". It named the theme chosen before.
- Fields that open with text in them, such as Rename and a recipient taken back into "To", start with
  the cursor after it. It stood in front.
- At large text the title of a sheet no longer runs into its button, recipients grow with their names,
  and initials stay inside their circles.

Several shared parts still end in "…", such as the toast and the notice in a bar. They were left alone.

## For the lead

- The local copy is sealed SQLite, and series are expanded on the device. See Core's decision 0022,
  which is still "Proposed".
- `CalendarVisibility`, `checkWhileShown`, and `UniqueRun` exist in Mail and in Calendar. Sharing them
  needs a new module in Core.
- `AccountAvatarWiring.kt` exists in both apps, because decision 0007 keeps `avatar-ui` away from
  `accounts`.
- Three more parts repeat Mail's code and could move to Core: how search follows its room and the
  keyboard, the reading of typed addresses, and the address book.
- A change the server refuses without a clear reason is tried three times and then dropped.
- "This and future events" makes a new series first and then ends the old one. If the second step is
  refused, the new series is deleted again.
- A guest who changes only their reminder for "This and future events" still splits the series.
- Alarms: at most 64 at a time, up to 28 days before the event. The background sync runs every 4 hours.
- After a page change, taps are ignored for 240 ms, so the second tap of a double tap does nothing. Mail
  could turn this on with one line.
- The release build is not shrunk yet, and CI has no size check. Mail compares with its nightly build,
  and Calendar could now do the same.
- The data layer can move an event into another account, but no form offers it. Offer it, or delete
  `EventChanges.across` and `DraftChange.reissued`.
- Mail's `coverage` workflow refuses a run by hand for a pull request from a fork. Calendar's copy does
  not have that check yet.
- Two things seen in Mail: "Add another account" makes the end of its first run jump, and one slow
  account holds up the whole first run.

## Left out

Not drawn, or waiting for a decision. The plan's [Left out](calendar-client.md#left-out) has the
features. These are smaller:

- The app icon in the launcher. Core has the logo as `CalendarAppIcon`, but Android still shows its placeholder
  there, and iOS the template's.
- A line for the current time in Day and 3 days.
- The name of the account beside a calendar in the pickers, and on an invitation. With two accounts,
  two calendars called "Personal" look alike, and nothing says which account was invited.
- A month pill on the large phone of the Theme page.
- Search in Settings, and picking a photo for an account.
- Notifications on iOS.

## Known gaps

- Everything a screen reader says is in English only.
- Right-to-left text on one line that is too long is cut at its start.
- At 200 % text, the outline of a filter pill that is cut at the edge of the screen ends square.
- On a phone held sideways, the lower edge of a meeting of an hour stays behind the button of
  Availability.
- With a hardware keyboard, Enter on a person in "To" puts their address back into the field, but the
  cursor goes to another person.
- On the emulator the keyboard closes and opens again for a moment when a sheet opens over it, in Mail
  too. Check it on a phone.
- iOS keeps its copy of the calendars in device backups.
- A series that repeats within a day shows only its first event.
- A notification that was showing when its event was deleted does not come back with Undo.
- A change made between a save and its Undo can overwrite what another device wrote in the same field.
- A rule that repeats every second month or more on a day some months lack is not tested.
- "This and future events" moved to before the previous date can show one date twice.
- Deleting one date and then editing the whole series, while Undo still shows, can move that deletion
  to the new date. With Undo after that, the server can refuse the edit.
- When the server refuses a change made offline, a later one can bring part of it back: a second event
  after a refused move of the whole series, or a date's old value with that date's next change.
- If one date of a series in a hidden calendar is deleted elsewhere while its form is open, Save can
  make the series a second time.
- A change to one date is refused when another device has just taken back that date's last change.
- Some calendar apps ask again about a date when only its place changes. Once the user accepts such a date,
  nothing tells it from the others, so a swipe on the Invitations list then declines the whole series.
- An answer to one date can be lost in the organizer's calendar when their app had not seen it yet.
  That takes the first change to any date of that series, a change to the place or the guests of the
  answered date, or "This and future events". Other changes keep the answer.
- When two devices invite the first guest of an event at the same moment, only one of the two stays.
- A reminder that is due while the copy cannot be read waits for the next sync or start.
- When two reminders ring together, Android puts them into one bundle, in Mail too. A tap on the closed
  bundle opens Schedule and clears both. Opened up, each line opens its event.
- A shared calendar in which the user may change only their own events counts as read-only.
- A server limits how many people an event takes; Stalwart's limit is 20. The app does not check it, so
  a save with more fails with the usual toast.
- Invitations and updates travel as mail. Stalwart takes 25 mails an hour from one domain to one person
  unless its settings say otherwise, so the updates of a meeting that changes often can arrive late.
- After a burst of fast taps on the views and swipes, an event once opened by itself. It could not be
  repeated.
- An invitation that is only in a mail can come back after its event was deleted when this device never
  saw the event: when it was answered and deleted elsewhere between two syncs, and after a new install or
  the update that brings this. The first read then lists every coming event of the last 90 days that was
  deleted while its mail stayed. Declining takes it off for good.
- An event that this device made, and that is deleted elsewhere before the next sync, stays on the device.
  Stalwart leaves out of its changes what was both created and deleted since the state the device has.
- When the answer to a new event is lost and another device deletes the event before the retry, the
  retry makes it again, and its guests are told again. The search by `uid` finds nothing either way, so
  the app can't tell a deleted event from a request that never arrived.
- The app stops asking the server every 30 seconds when one activity takes the place of another, as when
  `am start` clears the task. The old one's `onStop` comes after the new one's `onStart` and marks the app
  as hidden, until it leaves the screen and comes back.
- For an unanswered series that is only in a mail, a later mail about one of its dates is not worked in.
- Of the mails that came before the first sync, only the newest 250 with a file from the last 90 days are
  looked at. A calendar file whose type is not `text/calendar` or `application/ics` is not found.
- When someone sends an invitation in the organizer's name, such as an assistant, it is in Mail only.
- When a whole series is deleted, someone who was invited to a single date keeps that date in their
  calendar. Stalwart sends them the cancellation by mail, but does not apply it to a copy of one date.

## Smaller decisions

For reference. None of these holds anything up.

### Schedule and events

- The spinner shows for a sync the user pulled, not for the one every 30 seconds.
- A selection on today moves to the new day at midnight.
- "No events" in the Month view waits until today is read.
- Coming back from an event keeps the month open. Over search results the month cannot be dragged open.
- All-day events and events over several days have two date buttons.
- An event without a length counts as 15 minutes. The hour that repeats in autumn is read as the
  earlier one.
- Save writes only what differs from the screen, so a field left alone keeps what another device wrote.
- A weekly rule moves along when the start moves to another weekday.
- A weekly rule that ends, on a date or after a count, names its weekdays like one without an end,
  and they move with the start. A rule with any other part the app cannot make names no weekdays.
- On someone else's event the calendar cannot be changed.
- People leaves out the user when they are the organizer.
- Deleting the last date left of a series deletes the series.
- When an event is deleted elsewhere while its form is open, Save makes it again without its guests.
  One date of a series comes back alone. A calendar that is gone is replaced by the default one.
- A series with a count and a rule the app cannot work out cannot be split.
- A form that opens again after a refused save covers whichever page is open.
- Several refused changes share one toast, such as "Couldn't save 2 events".
- "Try again" does not show that it is working.

### Invitations and people

- "Invite people" opens with the keyboard only while nobody is invited.
- "Send invites" is off until something changes, and for up to 5 seconds while the servers are asked.
- Whole-day invitations always read "Send invites", also when someone is busy.
- Going back from Availability drops the moved time.
- Someone already invited counts as free at the event's own time, unless their server says that something
  they agreed to is there too. For someone who accepted the event, the two cannot be told apart. Someone
  who answered Maybe and has another event that they did not accept counts as free too.
- The status lines use first names.
- "To" ignores the addresses and the login of the event's account. The user's other accounts can be
  invited.
- People invited elsewhere while the page is open stay invited, but "To" does not show them.
- Blocks in Availability do not say where an event takes place. A tentative time counts as busy.
- Reminders are private, so changing them tells nobody. "This and future events" always asks the guests
  again, because it makes a new series, and a server sends that only to people without an answer. "Save"
  does not say so, on the form and on "Invite people" alike.
- Someone invited to a single date counts as a guest of the series.
- An answer the server cannot match to a guest counts as refused.
- Invitations come only from calendars the user may answer in. A shared calendar has to be subscribed.
- Copies of an event in two accounts are known by its `uid`. Where a server gives none, each is an event of
  its own. A copy neither clashes with the event nor shows in your Availability column.
- Contacts are read again after 5 minutes, a search finds up to 20 people, and answers about free time
  are kept for a minute.

### Importing and exporting

- The messages the approved list did not name: "No events in …" for an empty calendar, "Everything is already
  here", "This server can't read calendar files", and "Connect an account to import calendars".
- A calendar with nothing new in it starts as "Don't import".
- New calendars get the colors that are used least. The color in a file is not read.
- Import and Export are words in the bar of the Calendars page, and the page without calendars offers the
  import in its middle. The frames draw neither.
- Servers are told not to write to the guests of an exported event. After an import, a server may then not send
  later changes of that event either.
- An export also holds declined and cancelled events and drafts. The toast counts a series once.
- An export fails when an account was never read completely, instead of leaving events out.
- Google and Apple may not show an exported meeting link or a second place, as they do not read these properties.

### Search, settings, and reminders

- A search starts 300 ms after the last letter. A filter over the results leads back to the filters.
- A picked calendar that disappears leaves the search.
- A new calendar takes no events until the server has it. If the app restarts before that, its page
  closes.
- When the server refuses a new default calendar, the one before comes back.
- A refused change to a read-only account is dropped.
- The time of the last sync is for all accounts together.
- "Connect an account" in Calendars opens Accounts, and Back goes to Settings from there.
- The app asks for notifications in the first run, and once more when the first reminder is saved.
- Only a reminder that became due since the last check makes a sound. A tap opens its event over the
  open page and takes the notification away.
- The small schedule on the Theme page follows the theme in use.
