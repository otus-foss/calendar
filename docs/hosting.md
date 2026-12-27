# Hosting and CI

[Otus Calendar on GitHub](https://github.com/otus-foss/calendar) hosts development, pull requests,
issues, and CI. Core's [hosting guide](https://github.com/otus-foss/core/blob/main/docs/hosting.md) describes the workflows, when they run,
the shared actions, and the runners for every Otus repository.

New clones go next to core, which Calendar builds from source:

```sh
git clone git@github.com:otus-foss/core.git
git clone git@github.com:otus-foss/calendar.git
cd calendar
cp .githooks/commit-msg .githooks/pre-commit .git/hooks/
```

CI checks Calendar out to `calendar` and core beside it, on the Core branch with this
branch's name, else the one named after the pull request's base, else `main`. core is public, so
the checkout needs no key.

The `nightly` workflow publishes a signed APK of `main` each night that Calendar or Core changes; see
[nightly builds](nightly.md).
