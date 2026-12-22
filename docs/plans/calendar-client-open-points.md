# Open points of the Calendar client

The client was built from Figma, the issues, and the design talks, with nobody to ask. This page lists
what was decided on the way. Settle a point, move what stays into [the plan](calendar-client.md), and
delete it here.

Contents: [On screen, but not drawn](#on-screen-but-not-drawn) ·
[Different from the drawings](#different-from-the-drawings) · [How it behaves](#how-it-behaves) ·
[What Mail gets](#what-mail-gets) · [For the lead](#for-the-lead) · [Left out](#left-out) ·
[Known gaps](#known-gaps)

## On screen, but not drawn

Each of these needs a yes or a no.

| Where | What | Its job |
| --- | --- | --- |
| Settings | Appearance, with Mail's Theme page | Theme, font, date format, animations |
| New calendar | An Account row, only with several accounts | Says which account gets the calendar |
| Schedule, Invitations, Calendars | "Loading events" and the like, and "Couldn't load events" with Try again | The first sync, and when it fails |
| The same pages | One line above the list, such as "Couldn't reach the server." | What shows may be old |
| Event rows and blocks | A menu when held, with the actions of the event's page | Long-press options from the whiteboard |
| Invitations | Swipe right accepts, swipe left declines | Swipe actions from the whiteboard |
| Pending invitations | A dashed block in the grids, a hollow bar in lists | Not decided yet |
| Someone else's event | The bar of the invitation page, with the answer marked | Changes an answer later |
| Availability | "No free time in the next two weeks" | Next free time found nothing |
| Event form | "Discard this event?" and "Discard your changes?" | Leaving a form with changes |
| Deleting a whole series | A confirmation instead of Undo | It takes past events too |
| Repeat and Reminder sheets | A first row for a rule or a time the app cannot make itself | Keeps what another app set |
| First run | A step about notifications | Reminders need the permission |
| Settings, Reminder | "Notifications are off" | Reminders would not show |

## Different from the drawings

Parts of Core that Mail uses were kept as they are:

- The time picker's minutes do not wrap around. The search and edit symbols are two-tone.
- Letters in setting rows and sheets stand further apart. Names in lists of people are regular, not semibold.
- "To" has a wider label and smaller avatars. A toast is as wide as its text.
- Accounts show their addresses as pills, and the heading has a help button.
- Rows of a page are 8 dp from the edge, as Mail's are. They are drawn at 16 dp.
- The lines between the rows of "Delete repeating event" are a little stronger.

Others follow from how the app works:

- Day and 3 days open near the current hour. The drawing opens at 08:00.
- "Next free time" goes away once everyone is free, as drawn. Nobody can step on to a later time.
- On phones 360 dp wide, "New event" shows only its symbol, or the four views would not fit.
- At large text the month's name shrinks down to the normal size before it fades. The date in the Save
  bar keeps its size.

## How it behaves

### Schedule

- Agenda shows only the selected day. A sideways swipe goes to the next one.
- In Month, arrows and swipes turn the month and leave the selected day. "Upcoming" lists what is left
  of today and all of tomorrow.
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

- An answer counts for the whole series. A pending invitation does not block your time. Declined and
  cancelled events are hidden.
- The list and its number cover every account, whichever one the sidebar shows.
- An invitation that has ended leaves the list within a minute.
- Next free time is the closest free slot between 08:00 and 18:00, up to two weeks ahead.
- Whole-day events and timed ones do not count as a clash.
- Stalwart tells nothing about other people's time unless they allow it, so it often reads "unknown".
- Send stays off, without a reason, while "To" holds text that is no address.
- People have initials, not their contact photos.

### Search

- It looks through what is on the device, in the calendars that show. A series is one row. The Date pill
  reaches five years ahead.
- Results open at today, with the past above.
- ✕ clears the text and keeps the cursor in the field. It shows only when there is something to clear.

### Settings and reminders

- With one account there is no switcher, no account name in the sidebar, and no heading in Calendars.
- The default calendar is saved on the server for its account, and on the device for the app.
- A read-only calendar has dimmed rows, without a reason.
- Removing an account drops its changes that were not sent yet.
- Reminders ring for shown calendars only, and once for an event that is in two accounts.
- "1 day before" is the same time on the day before, also when the clocks change.
- On a locked screen that hides content, a notification reads only "Reminder".
- A new event follows the app's reminder setting, not the calendar's own default.

## What Mail gets

Mail uses the same parts, so five of its settings pictures change:

- A row that waits for another setting is dimmed as a whole. Before, only its symbol was.
- Long values, search queries, and page titles fade out. Before, they ended in "…" or were cut.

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
- "This and future events" with a new calendar also moves the earlier events.
- A guest who changes only their reminder for "This and future events" still splits the series.
- Alarms: at most 64 at a time, up to 28 days before the event. The background sync runs every 4 hours.
- After a page change, taps are ignored for 240 ms, so the second tap of a double tap does nothing. Mail
  could turn this on with one line.
- The release build is not shrunk yet, and CI has no size check. Mail compares with its nightly build,
  and Calendar has none.

## Left out

Not drawn, or waiting for a decision. The plan's [Left out](calendar-client.md#left-out) has the
features. These are smaller:

- An app icon. Android shows its placeholder, and iOS the template's.
- A line for the current time in Day and 3 days.
- The name of the account beside a calendar in the pickers. Two calendars called "Work" look alike.
- A month pill on the large phone of the Theme page.
- Search in Settings, and picking a photo for an account.
- Notifications on iOS.

## Known gaps

- Everything a screen reader says is in English only.
- Right-to-left text on one line that is too long is cut at its start.
- iOS keeps its copy of the calendars in device backups.
- A series that repeats within a day shows only its first event.
- A notification that was showing when its event was deleted does not come back with Undo.
- A change made between a save and its Undo can overwrite what another device wrote in the same field.
- A rule that repeats every second month or more on a day some months lack is not tested.
