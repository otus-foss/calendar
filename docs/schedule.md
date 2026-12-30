# The Schedule

The page the app opens on: `feature/schedule`, connected to the app by `app/pages/SchedulePage.kt`.

## State

`ScheduleState` holds what the user picked in a `ScheduleSelection`, which the page saves:

- One selected day drives all four views. No day means today, so the selection follows the date
  past midnight. A day picked ahead does the same once it is today.
- The month shown by the date room and the pill follows the selected day until the user turns it.
  Paging the Month view turns the month and keeps the day.
  An open date room is saved with the page, so it comes back open on the month that was browsed.
- The Month view lists what is coming today and tomorrow. A tapped day, or any day other than
  today, lists that day instead.

The view is a device setting, so the app reopens on it.

The state loads two ranges of events: three weeks around the selected day, and the shown month with
its neighbors. A swipe therefore never shows an empty page first. `keepTime` moves today and the
time on while the app is on screen.

The app keeps what was read (`ScheduleWindow` in `CalendarStates`) while other pages are open, so
coming back draws at once. The page is blank only before the first read. After that, a day that is
not read yet shows its heading.

New event starts on the selected day: at the next full hour today, at 09:00 on another day.

## Views

The four views share one `DateRoom` in the panel. The Month view passes `restsAt` the month, so the
week strip unfolds into it. Dragged down, the month opens on `DateStop.Events`, where each event is a
bar with its name. `room.alone` fades the page under it, as under the year. `ScheduleDays.events` gives
the room every loaded event once, and `EventTime.joinsDays` says which of them are one line over their
days. A short window (`isShortWindow`) has no room for a month in the panel,
so the Month view puts it in a `MonthCard` on its page there and the panel keeps only its header.

A held row lifts with its actions through `OccurrenceRow`, on every page that lists events.

Agenda, Day and 3 days page sideways through `DayPager`. The page at rest is the selected day: a
swipe, or a touch that stops a slide, moves the selection there. A day at most a page away slides
in, and a farther one shows at once. `DayPages` numbers the pages anew only at rest, so a page on
screen never changes its days.

A row in a list shows the hours its event takes of that day (`rowTimes`): what began the day before
starts at 00:00, and a day filled from midnight to midnight reads "All day".

Day and 3 days are one grid and keep one scroll position. Changing the view keeps the day.
Spreading two fingers steps from Month to 3 days to Day, and closing them steps back. Agenda takes
no part.

## Search

The Schedule has no search of its own. It lends one its header, the panel's room, the pills, the
bar and the page through `ScheduleSearch`, and `app` passes an implementation to `SchedulePage`.
Without one the page shows no search button.
