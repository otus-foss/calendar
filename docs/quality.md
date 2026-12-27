# Quality gate

Core's [quality guide](https://github.com/otus-foss/core/blob/main/docs/quality.md) describes the commands, the convention plugins, the
shared tools and rules, file-length exceptions, commit messages, and coverage for every Otus
repository. Calendar runs them from its core checkout; see
[shared libraries](shared-libraries.md). This guide covers what only Calendar adds.

## Commands

Requires JDK 21, Python 3.11+, the Android SDK, and an core checkout at `../core` or at
`otus.core.path`. One-time setup:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements-quality.txt
cp .githooks/commit-msg .githooks/pre-commit .git/hooks/
```

During development, batch edits and run the linters plus the test classes affected by the change:

```sh
./gradlew spotlessCheck detekt ruffCheck ruffFormatCheck
./gradlew :androidApp:testDebugUnitTest --tests 'com.otusfoss.calendar.OnboardingTest'
```

Use `:shared:testAndroidHostTest --tests '<fully qualified class>'` for shared tests.

| Command | Scope |
| --- | --- |
| `checkTooling` | `qualityCheck` |
| `checkAndroidBuild` | Android lint and debug assembly |
| `checkTests` | Shared's host tests and the app's unit tests, screenshot tests included |
| `checkAll` | all three |

Robolectric starts `TestOtusCalendarApplication` in place of the app's own. It ends the app's
background work with each test, so none of it fails in the next one.

## Screenshot tests

Each screen has a Roborazzi screenshot test in `androidApp/src/test`, drawn with Robolectric's
native graphics on the British 412 dp phone that `robolectric.properties` sets. A test captures through
the `screenshot` helper in `Screenshots.kt` and compares the image with the PNG in
`androidApp/src/test/screenshots/`. After an intended visual change, record the new images, look
at each changed PNG, and commit them with the change:

```sh
./gradlew :androidApp:testDebugUnitTest -Proborazzi.record
```

## Coverage

```sh
./gradlew koverXmlReportCoverage koverHtmlReportCoverage
python3 ../core/tools/coverage_report.py build/reports/kover/reportCoverage.xml --base origin/main
```

The `coverage` workflow runs the same report and comments it on the pull request.

Calendar has no Python tools of its own, so it has no `architectureTest`, and Ruff finds no files
to check until it gets some.

## iOS

Swift formatting and lint and the full iOS app build need macOS; they are not part of `formatAll`
or `checkAll`. On macOS install `nicklockwood/SwiftFormat@0.63.1` and `realm/SwiftLint@0.65.1`
via Mint, then run:

```sh
mint run swiftformat iosApp
mint run swiftformat --lint iosApp
mint run swiftlint lint --strict
```

SwiftFormat uses `--commas inline` to match SwiftLint's trailing-comma rule. SwiftLint's
`file_length` rule is off, because Core's architecture check enforces the Swift limit.

Shared Kotlin iOS source compilation can also run on Linux with
`./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64`.

## CI

The `quality` workflow's `check` job runs `checkAll` as four parallel jobs: `checkTooling`,
`checkAndroidBuild`, and `checkTests` in two shards that split the test classes by name. The `ios`
job runs Swift formatting and lint plus a simulator build on macOS 15 with Xcode 26.3. See
[hosting and CI](hosting.md).
