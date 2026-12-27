# Plan: the Calendar client

Builds the whole client from the Figma page "Calendar · Rebuild". The architecture is in Core's
decision 0022. This plan says how the app behaves, who builds what, and how it is checked.
What was decided without a drawing or an answer is in the [open points](calendar-client-open-points.md).

Contents: [Behavior](#behavior) · [Rules for all packages](#rules-for-all-packages) ·
[Wave 1](#wave-1) · [Wave 2](#wave-2) · [Wave 3](#wave-3) · [Left out](#left-out)

## Behavior

Everything here is decided. A picture name in `code` is a file in the design folder.

### Pages

| Page | Opens from | Chevron | Pictures |
| --- | --- | --- | --- |
| Schedule, the first page | app start | opens the sidebar | `agenda`, `day`, `three-days`, `month-upcoming` |
| Invitations | sidebar row | back to Schedule | `invitations`, `invitation-accepted` |
| Settings | gear in the sidebar | back to Schedule | `settings` |
| Accounts, Appearance, Theme, Calendars, Calendar | Settings | back | `accounts`, `connect-account`, `calendars`, `calendar` |
| Event | any event row or block | back | `event-details`, `event-details-overlap`, `invites-sent` |
| Event form | New event, Edit, a held empty time | back | `new-event`, `edit-event` |
| Invitation | a row of Invitations, a proposed event | back | `invitation` |
| Invite people, with Availability inside it | the invite button of Event | back | `invite-people`, `availability-clash`, `availability-free` |

System back from Invitations and Settings returns to Schedule too, and a swipe opens the sidebar on
all three. Pages slide, keep their state, and survive rotation and process death as in Mail.

### Schedule

- **Views:** Agenda, Day, 3 days, Month, in the switch of the action bar. New event is the only
  accent button. The app reopens on the last view used.
- **One selected day** drives every view. Agenda, Day, and 3 days show the week strip in the panel.
  The page heading names the day ("Wednesday, 14 October"). 3 days has no heading, since each column
  names its day.
- **Agenda** lists the selected day: whole-day events first, their time column reads "All day". A day
  without events shows `agenda-empty`.
- **Day** is one column. Events that overlap stand side by side. **3 days** starts at the selected
  day; an overlapping event sits inset on top of the earlier one. Whole-day events have a row above
  the hours, which is there only when one of the shown days has any.
- **Month** shows the month in the panel, which rests on it. The week strip unfolds into it on the way
  from another view. Below the panel stand the coming events under "Today" and "Tomorrow". Tapping a
  day lists that day instead, under its own heading. A window under 480 dp tall has no room for that,
  so the month is a card there that scrolls with the events. Its label in the pill has no chevron, and
  ‹ › change the month.
- **The month opens** in the Month view. Dragging the panel down stretches the month to just above the
  action bar, and its lines and dots grow into bars with the events' names, following the finger. The
  list under it fades out. A bar looks like the event's block in Day and 3 days: dashed while proposed,
  dim on slanted lines when declined. A day has its lines first, the longest on top, then its other
  whole-day events, then the rest by start time. Tapping anywhere in a day closes the month on that
  day's list, and back closes it too. Bars are not buttons. ‹ ›, Today and swipes turn it while it is
  open. In a window under 480 dp tall nothing opens.
- **Holding an event** in a list lifts its row, dims the rest of the app, and shows its actions under
  it. A block in Day or 3 days keeps the menu at the finger.
- **Sideways swipes** on the page move by one day, three days, or one month. On the week strip they
  move by a week and keep the weekday; on the open month grid by a month, and on the year by a year,
  both without changing the selected day.
  The month's name in the pill turns the same way, and so it does for the arrows and Today. The year
  beside it stays still until it changes.
- **The panel's stops** (Agenda, Day, 3 days): week strip, month, whole year. Tapping the date in the
  pill goes week → month → year → week, and dragging the panel moves between them. Tapping a day
  selects it and closes the panel. Tapping a month in the year opens that month. The open panel ends
  under what it shows, in the grab handle, and leaves the action bar clear. The month stop pushes the
  page down, as in `agenda-month-open`. The year stands alone: the page fades out as it opens.
- **Today** stands at the end of the pill only while another day is selected or another month shows,
  and leads back. It fades in and out.
- **Lines and dots** under the days, in the strip and the month: an event of several whole days, or of at
  least 24 hours over more than one day, is one line under its days, at most two above each other. Every
  other event gives its days a dot: up to three, one per calendar, below the lines. A declined event has
  neither and shows in the open month only.
- **New event** starts on the selected day at the next full hour, or at 09:00 on another day than
  today, and lasts 30 minutes. Holding an empty time in Day or 3 days opens the form at that time,
  rounded down to 15 minutes, with a haptic tick.
- **Holding an event**, a row or a block, opens a menu where the finger is, with the actions of the
  event's page: Edit, Invite people, Delete, or for an event of someone else Accept, Maybe, Decline.
  An event the user can only look at has no menu.
- **Pinching:** spreading two fingers goes Month → 3 days → Day, closing them goes back. Agenda takes
  no part. The switch in the bar moves with it.
- **Day and 3 days open** on a full hour: the one before now when today shows, else the one before
  the first event, else 08:00. Paging keeps the scroll position.
- **Refresh:** pull down on Agenda and Month, as in Mail's inbox. The app also syncs at start, when it
  comes back on screen, and every 30 seconds while it stays there, as often as Mail asks.
- **Loading, offline, errors:** until the device's copy is read, nothing flashes. While the first
  sync of an empty copy runs, the page shows Mail's loading look, never "No events". A sync that
  fails says so the way Mail's inbox does. Everything the device has stays usable.

### Which events show

- Those of shown calendars, of the account chosen in the sidebar's switcher or of all.
- Called-off events are hidden, and the page of one closes. A **declined event** stays in the Agenda,
  the grids and the lists under the month, dim and on slanted lines, so the user can still accept it. It
  gives no dot, does not remind, does not count as busy, and the search leaves it out. "Show declined
  events" in Settings, on by default, takes them away. A series the user declined altogether is hidden
  either way, or it would come back every week. A **pending invitation** shows as proposed: a dashed
  block in the grids, a hollow bar in rows. It does not count as busy, and a tap opens the invitation
  for that date. One that is only in a mail shows on no day.
- An event without a title reads "Untitled event".
- Times are shown in the device's zone, in 24 hours with a padded hour, "to" between start and end.

### Event page

- Header: the title. Calendar chip across the panel's edge. Rows: Date, Time, Location, Repeat,
  Reminder. A row without a value is left out, except Repeat and Reminder. A whole-day event has no
  Time row, and several days read as a range.
- Repeat and Reminder are buttons that open their sheet and save at once; for a repeating event the
  repeat sheet's change asks for the scope first. Without the right to edit they are plain text.
- "Also at this time" lists what overlaps, when something does. Whole-day events stay out of a timed
  event's list, and the other way round. "People" lists everyone with their answer: "Organizer", "Accepted", "Maybe", "Declined", "Pending".
- Bar: Delete, Invite, and Edit. An event of someone else has the bar of the invitation page
  instead, with the current answer marked. An event of a read-only calendar has no bar.

### Event form

- Rows as in `new-event`. The title has the focus in a new event. Save works without a title.
- Moving the start keeps the length. An end at or before the start means the next day. An event that
  goes past midnight and lasts longer than 12 hours shows both dates.
- **All day** on: the Time row closes, and Date shows two buttons with "to" between them, like Time
  does. The same two buttons show for a timed event that ends later than the next morning. A default
  reminder turns to None, unless the user picked one.
- The calendar chip offers every calendar that can be written to. An existing event only moves within
  its account.
- **Repeat**: Never, Every day, week, month, year. Weekly adds the weekdays with a line that reads the
  rule back. The day of the start is always on. A rule the app cannot make stands first in the list
  under its own name, checked, and stays until another is picked. The same goes for **Reminder**:
  None, At start time, 5, 15, 30 minutes, 1 hour, 1 day before.
- Saving a repeating event asks "Save changes to": Only this event, This and future events, All
  events. A changed rule cannot apply to one event, so that row is missing then. Moving an event with
  people asks everyone again. So does "This and future events", since it makes a new series, which a
  server sends only to people without an answer.
- Leaving a changed form asks before it discards, the way Mail's contact editor does.

### Deleting and Undo

- Delete closes the page at once. The toast "Event deleted" offers Undo; the change leaves the
  device when the toast goes. A repeating event asks first: Only this event, This and future events,
  All events. All events asks for confirmation and then goes without Undo.
- When a server refuses a change, it is taken back and a toast says "Couldn't save the event",
  "Couldn't delete the event", or the like. A change that only waits for the network says nothing.

### Search

Opens in the panel like Mail's (`search-open`, `search-results`, `search-shown`, `search-none`).
Three pills: People, Date, Calendars; each opens a sheet like Mail's filter sheets, and a set pill
names its choice. A series is one row with its next date. The results open at today, with what is
over above it. Tapping a result opens the event, and back returns to the results. Closing the field
returns to the view as it was. ✕ clears the text, then the filters, and puts the cursor back in the field.

### Invitations

- A pending invitation is an event with the user among its people, not as the organizer, without an
  answer, that has not ended.
- The server adds an invitation to the calendar only when it knows the sender. One from a stranger is only
  a mail. It is in the list and its count too, but on no day, until the user answers. See
  [invitations](../invitations.md#invitations-that-are-only-in-a-mail).
- The sidebar row shows their number. The list has the organizer's avatar, the title, who and when,
  and the date.
- The invitation page picks the calendar in its chip, from the same account. It starts at the
  calendar the event is in, else the account's default, else the first that can be written to.
- Accept, Maybe, and Decline return to the page before and show "Invitation accepted", "Marked as
  maybe", or "Invitation declined" with Undo. The answer leaves the device when the toast goes.
- An answer counts for the whole series. Once the series has one, a date with a time of its own or with
  another answer takes the answer for itself alone: it moved and asked again, or was answered by itself.
- In the list, a swipe right accepts and a swipe left declines, with the same Undo, in Core's
  `SwipeActions`. Holding a row opens the menu with all three answers. Both take the calendar the
  invitation page would start with.

### Inviting

- "To" takes people from contacts, from earlier events, and any typed address, as Mail's recipient
  line does. People already invited are in it, and removing one takes the invitation back.
- Under it, one line says who is busy and who is free at the event's time, and "See times" opens
  Availability.
- **Availability** has a column for the user and each person, the user's own events by name, others
  as "Busy", and an outline at the event's time across all columns. People whose server does not tell
  have an empty column, and the line says "Ruby's times are unknown". More columns than fit scroll
  sideways.
- **Next free time** moves the outline to the free slot of the same length closest to the event's
  time on that day, in steps of 15 minutes, between 08:00 and 18:00 and not in the past, then on the
  following days up to two weeks ahead. It shows only while someone is busy. When nothing is free,
  the line that says who is busy reads "No free time in the next two weeks".
- The button reads "Send invites" when all is well, "Keep 11:00 and send" when someone is busy at an
  unmoved time, and "Move to 10:15 and send" when it moved. It returns to the event, with the toast
  "Invites sent". When people were only taken off, it reads "Save", as on the form, and there is no toast.

### Calendars and settings

- **Sidebar** (`sidebar`, `sidebar-hidden`): account switcher, gear, Invitations row, calendars by
  account. Tapping a calendar shows or hides it. Footer as in Mail.
- **Calendars** lists them by account with a switch; a row opens the calendar's page with Name,
  Color, Show events. "New calendar" asks for a name, and for the account when there are several, and
  takes the color the user's calendars use least. A right the server does not give disables the control.
- **Settings:** Accounts, Calendars, Show declined events, Default calendar, Reminder, and Appearance,
  which holds the Theme page, all with Core's rows. Default calendar is saved on the server as that
  account's default and on the device as the account to use. While the app may not show notifications,
  "Notifications are off" stands under Reminder.
- **First run:** Welcome, Connect, Notifications, Pick a look, You're set. The step about notifications asks
  for the permission that reminders need, over a stack of example reminders.

### Reminders

Alarms on the device, so they work offline. They follow edits, sync, time zone changes, and restarts.
A notification shows the title, the time, and the place, and opens the event. Events of hidden
calendars, declined, called-off, and unanswered ones do not remind. One event at one time reminds
once, even when it is in two accounts. Copies of an event are known by its `uid`, and by their keys where
a server gives none.

## Rules for all packages

**Layers.** Contracts are in `shared/src/commonMain/.../core/*/domain`, with sample data and fakes in
`androidApp/src/test/.../sample`. Screens depend on the contracts, never on data classes. If a contract
is wrong, change it in the smallest way and report it.

**Feature shape**, as in Mail: `feature/<name>/presentation/<Name>State.kt` holds the state and is
plain Kotlin that takes repositories, a `CoroutineScope`, and the `DeviceClock`. `screens/<Name>Screen.kt`
takes values and callbacks. `components/` holds the parts. `app/pages/<Name>Page.kt` connects them.

**Tests per screen package:** state tests with the fakes, one screenshot per picture with the same
sample data and name, the same main screen in Light and at 200% text, and interaction tests for the
main path. The sample clock stands at Wednesday, 14 October 2026, 13:40 in Zurich.

**Shared measurements** (dp and sp; names as in Core's tokens):

| Part | Values |
| --- | --- |
| Week strip | 16 from the side, 6 under the header row; 7 cells, each with a 46×62 fill, corner `button`; letter `detail` `text3`, `text2` on the fill; number `body` regular, today semibold `accentLight`; dots 5, gap 3; lines 5 tall, dots under a line 1.5 below it; selected `selectedFill`; 3 days one joined band |
| Open month | weeks share the height; number 3 from the top; bar one line of `badge` and 1 above and below, 2 apart, corner 4, the block's color strip 2.5 wide at its start |
| Panel at rest | the strip or the month, 2 more, then the grab handle's row of 28 |
| Month pill | 40 from the left, 312×44, fill `strokeBgDark`, padding 18 and 4, gap 8, chevron 14 in `text2`, arrows 16 |
| Page heading | 20 from the left, 20 above, 8 below, `title` semibold; cards 8 from the side |
| Event row | flat on the page, 64 tall, 20 from the side, gap 14; time column 44: start `label` `text1` over end `label` `text3`; bar 3×40; title `body` semibold; place `label` `text2`; held, it is a card on `bgDark`, corner `surface` |
| Time grid | 96 per hour; hour label 20 from the left, `detail` `text3`; lines `bgLight` from 64 to the right edge less 12; 3 columns with day lines, blocks inset 2, or 4 on a day alone |
| Event block | corner `small`, padding 5, end 6, bar 3, gap 8; title `label` semibold; place `detail` `text2`; the calendar's color at 20% over `bgRegular` with a 1 dp `bgRegular` outline; an overlap in 3 days is inset by 12%; at least 48 tall to touch |
| Whole-day row | label `detail` `text2`, blocks 30 tall |
| View switch | 62 tall, padding 6; tabs 52×50, symbol 22, gap 2, label `detail`; selected semibold on `selectedFill`, else `text2` |
| Form row | 62 tall, padding 4, label column 72 `body` `text2`, gap 8, hairline `bgLight` |
| Detail row | 60 tall, label column 56 `detail` `text3`, gap 8 |
| Sidebar row | 48 tall, padding 12, gap 14, icon 22; a calendar's is a disc or ring in its color |
| Invitations row | a sidebar row with a count badge at its end, on its page `selectedFill` |

## Wave 1

Seven packages in parallel, each in its own worktree. Files outside a package's list are changed only
for imports.

### C1: recurrence (Core, `jmap-calendars`)

Package `com.otusfoss.core.jmap.calendars.recurrence`, new files only, and `docs/recurrence.md`.

- `RecurrenceRule`: a value for JSCalendar's `RecurrenceRule` (frequency, interval, byDay with nth,
  byMonthDay, byMonth, byYearDay, byWeekNo, bySetPosition, count, until, firstDayOfWeek, skip), read
  from and written to JSON. A rule with parts we do not know reads as null and is never rewritten.
- `CalendarEvent.occurrences(from: LocalDate, to: LocalDate, zone: TimeZone): List<EventOccurrence>`:
  every occurrence that touches those days in `zone`. `EventOccurrence` has the `recurrenceId` (null
  for a single event), the event with its override applied, and its start and end in `zone`. It honors
  `recurrenceOverrides` (patches, `excluded`, added dates), `timeZone`, floating times, whole days, and
  `count` across ranges. A far away range is reached without walking every occurrence where the rule
  allows. A rule with an hourly or shorter frequency gives its first occurrence.
- Edits as pure functions that return JMAP patches or events: `patchedOccurrence(recurrenceId, changes)`,
  `excludedOccurrence(recurrenceId)`, `endedBefore(recurrenceId)`, and
  `splitAt(recurrenceId, changes)`, which gives the patch that ends the old series and the new event
  for this and the following ones, with later overrides moved over and `count` divided. Splitting at
  the first occurrence changes the whole event.
- Tests: spring and autumn time changes, whole-day events across them, 29 February, the 31st in
  short months with each `skip`, last Friday, second Tuesday, week start Sunday and Monday with
  interval 2, `count` and `until` (inclusive, with and without time), override moved out of and into
  the range, excluded first occurrence, added dates, midnight ends, an event over several days that
  began before the range, a series 30 years old, an event in Tokyo seen from Zurich, floating times,
  each edit and then expanding the result.

### C2: protocol (Core, `jmap-calendars` and `jmap`)

Everything else in `jmap-calendars`, plus `JmapConnections.accounts(loginId, capability)` in `jmap`:
every account of a session that has a capability. Docs in `docs/calendars.md`, `docs/jmap.md`.

- `Calendar`: all of the draft's rights, `isVisible`, `isSubscribed`, `isDefault`, `color`,
  `sortOrder`, default alerts with and without time. Patches to create, rename, recolor, show or hide.
  `Calendar/set` with `onSuccessSetIsDefault`.
- `CalendarEvent`: typed reads for title, places, notes, alerts, participants, organizer, `isDraft`,
  `status`, `freeBusyStatus`, `useDefaultAlerts`, `calendarIds`, `updated`, `sequence`; and a builder and
  patches for the parts the form edits. Unknown properties survive. Times keep their zone.
- Alerts: `OffsetTrigger` before the start as a `Duration`, relative to start or end; other triggers
  are kept and not shown.
- Participants: add and remove, answers (`accepted`, `tentative`, `declined`, `needs-action`), a reset
  of every answer but the organizer's, finding the user by `ParticipantIdentity` or address without
  regard to case or `mailto:`.
- `CalendarEvent/set` with `sendSchedulingMessages`, `/get`, `/query`, `/changes`, `Calendar/get`,
  `/changes`, `ParticipantIdentity/get`, all with `jmap`'s generic methods.
- `Principal/query` by email and `Principal/getAvailability`, with its busy periods as instants.
- Tests against JSON of the draft and of Stalwart 1.2.2. The private test server is described in
  the testbed folder: `jmap.py`, `provision.py`. Use the accounts `eli5@cal.test` to `eli8@cal.test` to
  look at real answers.

### U1: panel, week, month, year (Core, `designsystem`)

Owns `shared/panels`, `shared/dates`, and the new `calendar/month`. Pictures `agenda`,
`agenda-month-open`, `agenda-year-open`, `three-days`, `month-upcoming`, `month-day-selected`, `date`.

- `ContextPanel` gets an optional resting room below its header, which is always there. The panel's
  stops count from its height. Every page that has none looks and behaves as before.
- `WeekStrip`, `MonthGrid`, and `DateRoom`, which holds week, month, and year as the panel's stops:
  the strip's week grows into the month's row and the month into its place in the year, following the
  finger, with the paging described under Schedule. Values and callbacks only: shown month, selected
  days (one or three), today, events, week start.
- `MonthPill`: label, chevron, optional Today, optional arrows. `MonthCard` for the page.
- Check that `SpecificDatePicker` fits `date`; if the sheet is missing, compose it from the grid.
- A sideways swipe that starts on the strip or a grid pages it and never opens the sidebar. One on
  the header row still does.
- Tests: weeks across months and years, week start Sunday, Monday, Saturday, months of 4 to 6 weeks,
  three days across a week's end, today and selected on the same day, more than three calendars, each
  stop reached by tap and by drag, large text, right-to-left, screen reader labels such as
  "Wednesday, 14 October, today, 3 calendars with events".

### U2: bar, rows, forms, sidebar (Core, `designsystem`, and Mail's imports)

Owns `shared/actionbar`, `shared/sidebar`, `shared/forms` (new), `calendar/events` (new),
`calendar/controls` (new), symbols, and in Mail the imports that move. Pictures: the component sheet,
`agenda`, `new-event`, `event-details`, `repeat`, `sidebar`, `sidebar-hidden`, `default-calendar`.

- `ActionBar(tabs = …)`: labelled tabs in place of the icon group, one selected, as a tab list for
  screen readers. The selection slides. With large text the labels stay readable.
- `EventRow` and `EventGroup`: time column, color bar (hollow for a proposed event), title, place;
  "All day"; rows in one card. `CalendarChip`: dot, name, optional chevron, for the panel's edge.
  `WeekdayPicker` in the order of the week start. `ChoiceSheet` in `PickStyle.Check` lists the
  calendars: dot, name, check.
- Form rows: a label column and a slot, a row with a text field, a row with a switch, and a
  collapsible row. Move Mail's `ComposeLine`, `ComposeField`, `RecipientLine`, and `AddressInput` to
  `shared/forms` when they fit, else build on their parts.
- `SidebarInboxEntry` moves to `shared/sidebar` under a name that fits both apps. New
  `SidebarCalendarEntry`: filled check or ring in the calendar's color, a toggle for screen readers.
- A `view_3_days` symbol: `view_agenda` turned by 90°, made with `tools/symbols`.
- Tests and Roborazzi pictures for each, with long titles that fade, no place, 200% text, Light,
  Black.

### U3: time grids (Core, `designsystem`, and Mail's imports)

Owns the new `shared/day` and `calendar/grid`, and in `mail/read` the day blocks. Pictures `day`,
`three-days`, `availability-clash`, `availability-free`.

- Move `DayBlock`, `placeBlocks`, `DayBlockCard`, `DayTimeline`, and `ColorBar` with their tokens to
  `shared/day`. Mail's invite card stays as it is, with new imports.
- `TimeGrid` for one to three days: hours, lines, day labels, the whole-day row with blocks across
  days, blocks side by side on one day and inset on several, proposed blocks, taps on a block, holding
  an empty time, scroll state from the caller, clear room for the bar. An event before midnight and one
  after are cut at the day's edge. Blocks shorter than 30 minutes keep a readable height and do not
  cover a neighbor.
- `AvailabilityGrid`: a column per person, "Busy" blocks, the outline across all columns, sideways
  scrolling beyond three with the hours fixed.
- `Modifier.pinchSteps(onSpread, onPinch)`: one step per gesture, and it leaves scrolling alone.
- Tests for placement: three events at once, a chain where A meets B and B meets C, equal times, one
  inside another, whole days over the edge of the shown days, a day of 23 and of 25 hours, zero
  length, 60 events in a day. Pictures in Dark, Light, 200% text.

### A1: app shell and sign-in (Calendar)

Owns `app/`, `feature/onboarding`, `androidApp/src/main`, `androidApp/src/debug`, `iosApp`, `iosMain`,
the docs of the repository, and removes `feature/welcome`. Pictures `accounts`, `connect-account`.

- `CalendarPage` with every page of the table above, its saver, and `CalendarNavigation`, as Mail's.
  `App.kt` like Mail's: theme and locals, sidebar host, sliding pages with saved state, toasts, back.
- `app/pages/`: one file per page or group, each a stub with the title in Core's page frame for wave 2
  to fill: `SchedulePage`, `SearchSlots`, `EventPage`, `EventFormPage`, `InvitationPages`, `InvitePeoplePage`,
  `CalendarsPages`, `SettingsPages`, `AppSidebar`. `CalendarStates` holds what outlives a page: chosen
  account, toasts, accounts, avatars.
- `CalendarServices`: one per process, lazy wiring, a scope for toasts. Repositories come in wave 2.
- Accounts, Appearance, and Theme pages with Core's screens, working, with their stores.
- First run from Mail's: Welcome, Connect, Notifications (permission only), Look, Ready. Connect offers the accounts
  of the Mail build in the same channel above its button: one as "Continue as", several as a card with all of them
  picked. A tap copies their sign-ins (Core's decision 0023). `MailLoginProvider` offers Calendar's to
  Mail's first run in the same way.
- Android entry points: application, activity, device stores with Core's sealed storage, no backup,
  icon and splash as Mail has them, a debug-only network config that trusts user certificates.
  A build without accounts opens on the first run. iOS compiles with the same `App`.
- Tests: page saver for every page, back from each page, navigation, first run, connecting with a mock
  client: wrong password, no calendar capability, server not found.

### A2: storage and sync (Calendar)

Owns `core/cache`, `core/storage`, `core/sync/data`, `core/calendars/data`, `core/settings/data`, the
`.sq` files, `docs/storage.md`. Mail's `docs/storage.md` and `core/cache` are the model. Uses today's
`jmap` and `jmap-calendars`; what C2 adds is written here as small private calls and replaced later.

- The cache: server objects by login, account, kind, and id as sealed JSON, named values, one write
  transaction for objects with their state, recovery from a broken file, forgetting a login.
- `JmapCalendarSync` for `CalendarSync`: per login and account, `changes` from the saved state, full
  reading in pages when the server cannot say, several accounts per login, one run at a time, a problem
  of one login does not stop the others, clear reasons for offline, sign-in, and server errors.
- `StoredEvents`: every event in memory by key after the first read, as a flow, kept current by sync
  and queue. It must stay fast with 10,000 events.
- The change queue: a waiting change has an id, its account, what it changes, and whether it is held.
  It shows at once as a layer over the stored objects, survives the app closing, goes out in order,
  retries only when the server was out of reach, and is dropped with a `Refused` result otherwise.
  An event made offline keeps its key after the server names it. A held change goes out with `send`
  or at the next start.
- `CalendarRepository` and `SettingsRepository`.
- Tests: every path above, with a mock client and an in-memory database; a change during a sync, two
  changes to one event, a change to an event that waits to be created, app closed between send and
  answer, state lost, login removed while syncing.

### A3: shared presentation (Calendar)

Owns `core/*/presentation`. Text and sheets that two or more features need. Pictures `repeat`,
`reminder`, `default-calendar`, `calendar-color`, `save-repeating`, `delete-repeating`.

- `core/events/presentation`: labels as pure functions: time ranges, whole days, dates by the user's
  format, `Repeat` ("Every day", "Every weekday", "Every week", "Every 2 weeks until 3 March 2027",
  "Every Monday and Wednesday from 14 October"), reminders ("15 minutes before", "At start time", "1 day
  before", "None", "15 minutes before and 1 more"), answers, "Untitled event"; `ScopeSheet`,
  `RepeatSheet`, `ReminderSheet`.
- `core/calendars/presentation`: CSS color to `FolderColor`, `CalendarPickSheet` with every calendar
  in one card, as drawn.
- `core/sync/presentation`: `ChangeToasts`, which shows a held change with Undo, sends it when its
  toast goes, says when a change was refused, and lives in the process's scope as Mail's `MoveToasts`.
- Tests for every label with plural, year change, and both day orders; for the sheets; for toasts:
  undo, swipe away, time up, two at once, refused.

## Wave 2

Starts from the merged wave 1.

| Package | Owns | Pictures |
| --- | --- | --- |
| D1 events | `core/events/data` | |
| D2 people | `core/people/data`, invitation repository | |
| F1 schedule | `feature/schedule`, `SchedulePage` | `agenda*`, `day`, `three-days`, `month-*` |
| F2 event | `feature/event`, `EventPage`, `EventFormPage` | `event-*`, `new-event`, `edit-event`, `date`, `start-time`, `repeat`, `reminder`, `*-repeating` |
| F3 search | `feature/search`, `SearchSlots` | `search-*` |
| F4 calendars and settings | `feature/calendars`, `feature/settings`, `feature/sidebar`, their pages | `sidebar*`, `calendars`, `calendar*`, `new-calendar`, `settings`, `default-calendar` |
| F5 invitations | `feature/invitations`, `InvitationPages`, `InvitePeoplePage` | `invitation*`, `invite*`, `availability-*` |
| F6 reminders | `feature/reminders`, Android receivers and workers | |

**D1.** `EventRepository` and `EventSearch` over `StoredEvents`, the queue, and C1's recurrence.
Drafts become patches of only what changed. Scopes use C1's edits, "this and following" sends its two
changes together. Default alerts of the calendar count while an event uses them. Moving an event with
people resets their answers. Tests: each scope for save and delete, offline and online, a rule changed
for all, an occurrence edited twice, a whole-day event made timed and back, an event in another zone
moved, unknown properties kept, a read-only calendar, clashes with whole days and with itself.

**D2.** `InvitationRepository`, `PeopleSearch` over JMAP contacts, earlier attendees, and principals,
and `AvailabilitySource`. Tests: two logins invited to one event, an address in other case, a series
with one occurrence called off, an organizer who is the user, an ended invitation, a server without
availability, one that answers slowly.

**F1.** The page of the Schedule section, with search as slots that `app` fills.

**F2.** The event page, the form, deleting, and scopes.

**F3.** Search in the panel. Mail's search is the model.

**F4.** Sidebar, Calendars, Calendar, New calendar, Settings with its two choices.

**F5.** Invitations, the invitation page, Invite people, Availability with the free-time search as a
pure function. Tests for it: nobody known, everybody busy all day, a slot over noon, past times, a
meeting longer than the working day, two equally close slots (the earlier one wins).

**F6.** Alarms for the coming days, planned again after sync, edits, a restart, and changes of time or
zone; the notification; the worker that sends waiting changes and the one that syncs in the background.
Without the permission the Reminder row in Settings says so. Tests with Robolectric: planning, no
doubles, a moved event, a deleted one, an all-day event, a time change night, tapping the notification.

## Wave 3

1. Opus reviews each package; findings are fixed.
2. Each repository's `checkAll`, and the iOS compile.
3. Testers walk through the app on emulators against the private Stalwart server: signing in,
   every view, making, moving, and deleting events, series, invitations between two devices, offline
   use, restarts, reminders, large text, Light and Black.
4. Draft pull requests in Core, Mail, and Calendar.

## Left out

Not drawn, or waiting for a decision:

- A line for the current time.
- Swipe actions on event rows. A sideways swipe there already changes the day or the month.
- Notes, attachments, links, time zones, and "show as free" in the form. Their data survives edits.
- Deleting a calendar, subscribing to one, sharing, and publishing.
- CalDAV (Calendar #11), email to attendees (#6), auto-accept rules (#10), snoozing a reminder.
- Everything that joins the two apps (#5) besides copying a sign-in: opening calendar files from a mail, answering an invitation in
  Mail, going from an event to its mail, and mentioning an event in a mail.
- - OAuth. Sign-in uses an app password. Sign-in with a provider is in Mail on Android only; see
  Core's [decision
  0024](https://github.com/otus-foss/core/blob/main/docs/decisions/0024-provider-sign-in.md).
- Settings for density, first day of the week, working hours, and default length. The week starts by
  the device's region.
