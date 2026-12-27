![Otus Calendar](.github/banner.png)

Otus Calendar is the calendar app of the Otus suite for Android and iOS, using JMAP for
Calendars on the server you choose. It shares its design system and JMAP client with
[Otus Mail](https://github.com/otus-foss/mail) through [Otus Core](https://github.com/otus-foss/core).

It shows your calendars as an agenda, a day, three days, or a month, edits events and series, answers
and sends invitations, finds a time when everyone is free, searches, and on Android reminds you.
Everything but saving an import and seeing when other people are free works offline.

> [!WARNING]
> Otus Calendar is still in development. Expect bugs, missing features, and changes that break your
> settings between builds.

## Install

There are no builds yet. To try the app, [build it from source](#build-from-source). You need an account
on a server with JMAP for Calendars, such as [Stalwart](https://stalw.art), and an app password for it.

## Build from source

Otus Calendar builds Otus Core from a checkout next to this one. With JDK 21 and the Android SDK
installed, run:

```sh
git clone https://github.com/otus-foss/core
git clone https://github.com/otus-foss/calendar
cd calendar
./gradlew :androidApp:assembleDebug
```

For daily use on a phone, run `:androidApp:assembleDev` instead. It is the same app, but it runs
about as fast as a release.

On a Mac, open `iosApp/iosApp.xcodeproj` in Xcode to run it on an iPhone.

## Contributing

Read the [developer guide](docs/README.md) before you change code.

## License

GPL-3.0-or-later, with an [additional permission](LICENSE-EXCEPTION.md) that allows app-store
distribution while the source stays public. See [LICENSE](LICENSE).
