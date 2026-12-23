# Shared libraries

Code that Calendar and Mail both use lives in
[core](https://github.com/otus-foss/core). `shared/build.gradle.kts` lists what Calendar takes from
it:

| Module (`com.otusfoss.core:*`)     | What Calendar uses it for                                       |
| ---------------------------------- | --------------------------------------------------------------- |
| `designsystem`                     | `OtusTheme`, every visual element and component                 |
| `accounts`                         | Login, the connect sheet, and the Accounts page                 |
| `settings`                         | The Appearance and Theme pages and their state                  |
| `dateformat`                       | The date-format choice and how dates are written                |
| `storage`                          | Sealed and plain key-value stores                               |
| `avatar`, `avatar-ui`              | Account and attendee avatars                                    |
| `jmap`, `jmap-calendars`           | The JMAP session and calendar methods                           |
| `jmap-contacts`, `jscontact`       | Contacts, for attendee names and pictures                       |

`jmap-calendars`, `jmap-contacts`, and `jscontact` are declared for the calendar pages; no code
imports them yet.

Do not copy a Core page into Calendar: its changes belong in Core. Add a library when a Calendar
screen first needs it, not before.

## Building against Core

Calendar builds core from source: the checkout next to it, `../core`, or the one the
`otus.core.path` Gradle property names, for example in `~/.gradle/gradle.properties` or with
`-Potus.core.path=../core-worktree`. Gradle replaces each `com.otusfoss.core:<module>` with the matching
project of that checkout, and the build also takes Core's convention plugins, its version catalog
as `libs`, its tools, and its detekt configuration from it. Nothing is downloaded from GitHub
Packages and no Core version is pinned. See
[core's consuming guide](https://github.com/otus-foss/core/blob/main/docs/consuming.md).

Libraries that Core's catalog does not have, such as SQLDelight and WorkManager, are pinned in
`gradle/app.versions.toml`, loaded as `appLibs`, at the same versions as Mail's.

## Changing shared code

1. Change the library in core on a branch, and make the matching Calendar change on a branch
   with the same name.
2. Build Calendar against that Core branch locally. CI does the same: it checks out the Core branch
   with this branch's name, else the one named after the pull request's base, else Core's `main`.
   The `pull request` workflow adds the label `needs core` when Core has a branch of the same name.
3. Merge the Core pull request first, then Calendar's, so Calendar's `main` always builds against
   Core's `main`.

Core is the central owner of visual elements, reusable components, tokens, and symbols. Add new
ones there, even when Calendar is their only consumer. Calendar keeps feature screens and the adapters
that map calendar data into shared renderers.
