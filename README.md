# Ping

Phone-first support console for an indie developer's apps. Ping pulls GitHub issues, support mail and (once an app is live on Play) Play reviews into one place per project, clusters them into incidents deterministically, and lets an AI *suggest* replies that you confirm before anything is sent.

- Android 12+ (minSdk 31), built on the Hyle design system, `applicationId` `com.asoc.ping`. Repo and Gradle root name stay `csapp`.
- No telemetry. Credentials live in the Android Keystore. Export is a file you ask for (`issues-manifest.v1.json`).
- Nothing is sent without you confirming the exact text. See `CLAUDE.md` for the hard rules.

## Build
```
git submodule update --init
export ANDROID_HOME=/path/to/android-sdk LANG=C.UTF-8
./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain
```
JDK 17+. Submodules: `shared-libraries` (`com.asystemofcells:crash-recovery`) and `hyle-design-system` (`com.asystemofcells:hyle`).

## Docs
- `BUILD-SPEC.md` — original spec (WP0–WP6). `docs/EXECUTION_BRIEF.md` wins where they differ.
- `docs/STATUS.md` — what is done and at which ladder level.
- `docs/VERIFICATION.md` — owner checks on a real phone (not yet run).
- `docs/design/2026-11/` — design reviews.

## Licence
Apache-2.0 (see `LICENSE`).
