# Architecture

Both Otus repositories use the same conventions. Their package roots are `com.otusfoss.mail` and
`com.otusfoss.calendar`.

```text
androidApp/                         Android lifecycle and entry point
  src/main/kotlin/<package>/
iosApp/                             Swift host and Xcode project
shared/src/
  commonMain/kotlin/<package>/
    app/                            Construction and routing only
    core/                           What several features share
      <slice>/                      Flat contracts, or domain/data/presentation like a feature
    feature/<feature>/
      domain/                       Models, contracts, business behavior
      data/                         Repository implementations, local/remote adapters
      presentation/
        components/                 Feature-specific UI pieces
        screens/                    Complete *Screen.kt views
                                    State holders and UI state live in presentation
  commonMain/composeResources/      Strings and assets as needed
  androidMain/kotlin/<package>/     Android implementations
  iosMain/kotlin/<package>/         iOS implementations and framework entry point
  commonTest/kotlin/<package>/      Tests mirroring production packages
```

A feature has only the layers it needs. Only create directories when they contain real
functionality. `feature/onboarding` has a presentation layer only: the first run takes its state and
callbacks from `app`.

Features never import each other. When two features need something, it moves to `core`; when a
feature shows another's screen, it takes a slot that `app` fills. The checker applies the layer
rules inside a core slice too. Mail's [architecture](https://github.com/otus-foss/mail/blob/main/docs/architecture.md)
shows the layout with its features and core slices.

Dependency direction: app wiring may assemble every layer; presentation depends on domain; data
implements domain contracts. Domain depends only on portable contracts and libraries. Core and
design system cannot reach into features. UI hierarchy is elements → components → screens: arrows
mean composition, so screens may use components and elements directly.

Design-system elements/components and feature components are driven by values and callbacks.
ViewModels and navigation are connected at screen entry points. Networking, persistence, and
synchronization do not belong inside UI components.

Code shared with Mail lives in core, which Calendar builds from source; see
[shared libraries](shared-libraries.md). Code moves there when both apps need it, and new visual
elements, components, tokens, and symbols start there even when only Calendar uses them. Other
shared package names do not share code across Git repositories. Accounts, contacts, and settings are
expected feature areas; Mail and Calendar add their own domain features as implemented.

The architecture checker enforces paths, package alignment, UI locations, import/reference
boundaries, and selected forbidden APIs. It is a source-level guard, not a Kotlin type resolver:
transitive behavior, aliases hidden behind third-party APIs, and semantic design quality still
require review. Promote important boundaries to Gradle modules as the system grows.

The Android host currently uses the system placeholder icon. Production launcher artwork is a
separate design task. Application backup is disabled until account-data backup requirements are
defined.

## App shell

`App` takes three things from the platform: `SharedSettings` (theme, font, date format, animation
speed), `CalendarServices` (login store, device stores, accounts, avatars, the calendars and their
sync, the process's work scope), and `FirstRun`. Android builds the services once in `OtusCalendarApplication`, iOS once per
process in `MainViewController`.

- `CalendarPage` is the page on screen. A page knows its parent, which system back and the chevron
  lead to. Schedule, Invitations, and Settings are the sidebar's destinations; a swipe opens the
  sidebar on them. A page that shows one thing holds its domain key.
- `CalendarPageSaver` saves the page, keys included, so it survives the activity being recreated
  and the process being stopped. Every new page needs a saved form there.
- `CalendarNavigation` moves between pages: `go` opens one, `back` returns to its parent and drops
  what the left page had saved.
- `app/pages` has one file per page. Each takes a `PageContext`, which holds the states, the
  settings, and the navigation, and pages with a key also take their page. A page file connects a
  feature's screen to them and holds no behavior of its own.

To add a repository, make it a `by lazy` property of `CalendarServices`. One over calendars or
events is built from `deviceCalendars`. One that keeps something else per login opens its store with
`stores.sealed` and joins the lifecycles of `accounts`, so that removing the account removes the
data. Hand its state to pages through `CalendarStates`.

What the app keeps on the device and how it reaches the server is in [storage and sync](storage.md).

What a held event offers is the same on every page: `eventActions(page)` gives a page the menu, and
`App` shows what deleting asks.

The first page's state, views and search slot are in [the Schedule](schedule.md).

The event page closes when its event is deleted elsewhere while the page is open. While an event waits for the
user's answer it shows the invitation page, also for an [invitation that is only in a
mail](invitations.md#invitations-that-are-only-in-a-mail). After the answer it shows the event, and on someone else's event the
answer bar takes the place of the edit bar. The event form stays open over a deleted event, and Save makes it again
as a new one, without its guests; one time of a series that goes on comes back alone. A rule the app cannot make
comes back with it, and where that rule would mean something else, such as after the date changed, Save waits until
another repeat is picked. A line above the bar then says "This repeat can't be saved again", and its Change repeat
opens the repeats.

Another device can change an event while a question or a form is open here. Saving puts only the user's own changes
over the event as it is by then, so a guest taken off elsewhere stays off. What is asked follows the event too: one that
became a series asks which of its events a change is for, and a change that nobody was asked about never goes to a whole
series. When a series is ended elsewhere, only its first date stays. A change or deletion of another date, picked before
that, leaves the one that stays alone, and the form makes the date again as a new event, without its guests. A
deletion of one date is refused when the series was moved meanwhile, since that date cannot be told any more.

An open page follows its date when another device moves the whole series in time, or splits it with "This and future
events" and links the two parts, as Otus does. An event that is missing counts as deleted only once its account has
been read in full; until then the page and the form wait.

A new event never moves to another account by itself. When its calendar is gone it takes the default of the same
account. When the account is gone too, or the device could not read it, the calendar chip says "None" and Save waits
until the user picks one or the account is back. The account picked in the sidebar stays picked in the same way.

The form closes before its save is answered. A refused save shows a toast that stays. What was typed is on
the device by then, so the toast is back after a restart (see [storage](storage.md)). The screen that saved may be
gone, so the toast's action only says which form it wants, and `App` shows it, with what was typed, over whichever
page is open. Back returns to that page as it was (`RefusedFormPage` in `app/pages/EventFormPage.kt`).

Code that runs without a screen, such as an alarm or a worker, reaches the app through
`CalendarServices` as well. See [reminders](reminders.md).

## Sidebar, calendars, and settings

The sidebar switches between every account and one, links to Invitations and Settings, and shows or
hides calendars by a tap. With one account it has no switcher and no account caption. A calendar
change shows at once; if the server refuses it, it goes back and a toast says so. The footer names
the channel and version the platform reports: on Android the channel follows the package suffix
(`.dev`, `.nightly`, none for a release).

Settings > Calendars lists every account's calendars with their switches, and a row opens one
calendar's name, color, and visibility. A calendar whose events the user can't change can only be
shown or hidden. One the server has yet to make takes no events, but it can be renamed, recolored,
shown, and hidden, and its open page follows it to the key the server gives it. A color is stored as
its CSS name; any other color a server sends shows as the nearest of the eight and is kept until the
user picks one. New calendar is offered while some account's calendars capability says
`mayCreateCalendar`.

Where the app asks for a calendar, a row whose name another row also has says under it whose it is: the account's
name, or the account's address when the account names match too.

A default calendar picked in Settings is saved on the device and as its account's default on the
server, and goes back on both if the server refuses it, also when the refusal comes later (see
[storage](storage.md#the-default-calendar)). The reminder stays on the device.

Settings > Changelog lists every change in the installed build, from `composeResources/files/changelog.txt`. Core's
`tools/app_changelog.py` writes that file; run `python3 ../core/tools/app_changelog.py` from Calendar's root to refresh
it. Nightly builds do this themselves. See Core's
[shared features](https://github.com/otus-foss/core/blob/main/docs/shared-features.md#changelog).

Settings > Contributors is Core's `ContributorsScreen`: everyone who contributed to Otus on GitHub. Opening it,
once per run of the app, asks `api.github.com` for the contributors of the four Otus repositories and
`avatars.githubusercontent.com` for their pictures. GitHub sees the device's IP address and the HTTP client's
default headers, and no account. Calendar stores none of it and contacts neither host before the page opens.

Settings > License shows the GNU GPL and the additional permission for app stores in full. Source code opens Calendar's
repository in the browser, and Other software lists what others made that is in the installed build, each with its
license. That list is `composeResources/files/other_software.json` in `androidMain` and `iosMain`. After a dependency
changes, run `./gradlew updateOtherSoftware` and commit both files; `qualityCheck` fails until then. See Core's
[shared features](https://github.com/otus-foss/core/blob/main/docs/shared-features.md#other-software).

## Shared libraries

The design system and the account, settings, avatar, date-format, storage, and JMAP libraries come
from core; see [shared libraries](shared-libraries.md). All visual elements, components, tokens,
and symbols live in Core. A new element or reusable component belongs in Core even when Calendar is
its only current consumer. The checker rejects local production design-system code.
