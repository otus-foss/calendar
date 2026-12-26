# Nightly builds

`.github/workflows/nightly.yml` publishes a signed APK of `main` as a prerelease of this repository, each night
that Calendar or Core changes, and when it is started by hand. It works like Mail's; see
[Mail's guide](https://github.com/otus-foss/mail/blob/main/docs/nightly.md) for the jobs, the numbering, and the notes.
What differs:

- The app id is `com.otusfoss.calendar.nightly` and the name is "Otus Calendar Nightly".
- The app does not check for updates. Install a newer APK from the
  [releases](https://github.com/otus-foss/calendar/releases) over the old one.
- `provenance.json` names the commits as `calendar` and `meta`, which is Core.

## Signing key

Calendar uses Mail's nightly key. The two nightly apps offer each other their sign-ins only when their keys match; see
Core's [decision 0023](https://github.com/otus-foss/core/blob/main/docs/decisions/0023-copy-sign-in.md). Add it once:

```sh
base64 -w0 otus-nightly.p12 | gh secret set OTUS_NIGHTLY_KEYSTORE -R otus-foss/calendar
gh secret set OTUS_NIGHTLY_KEYSTORE_PASSWORD -R otus-foss/calendar
```

## Local build

```sh
./gradlew :androidApp:assembleNightly -Potus.versionCode=1 -Potus.versionName=22.12.26
```

The build is unsigned, and Android will not install it.
