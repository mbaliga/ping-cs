# Ping

Phone-first support console for an indie developer's apps, built on the Hyle design system. Ping pulls GitHub issues, support mail and (once an app is live on Play) Play reviews into one place per project, clusters them into incidents deterministically, and lets an AI *suggest* replies that you confirm before anything is sent.

- Android 12+ (minSdk 31), `applicationId` `com.asoc.ping`. Repo and Gradle root name stay `csapp`.
- No telemetry. Credentials live in the Android Keystore. Export is a file you ask for (`issues-manifest.v1.json`).
- Nothing reaches a person or a public tracker until you see the exact text in a review sheet and **hold Send**. Only three things can be sent: a Play reply, a GitHub comment, a GitHub issue. Ping never sends email; it opens your mail app. See `CLAUDE.md`.

## Ten minutes
1. Install; the guided first run asks for a project, a GitHub token (then a repo from a list), and your support mailbox (IMAP app password). Skip any step.
2. You land in the **Inbox** (the centre room): what needs you, what is open, what is quiet. Pull down to sync.
3. The compass at the bottom moves between rooms: **Projects** (west), **Incidents** (north), **Replies** (east), **Settings** (south). Back always returns to the Inbox. Pinch the Inbox (or tap Overview) for the week's **Pulse**.
4. Open a line → reply, or comment on the issue → review the sheet → hold Send.
5. Settings → Models picks where AI suggestions come from: ASOM on this phone, or a cloud provider with your own key.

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
- `app/src/test/screenshots/` — Roborazzi goldens of the rooms (light, dark, 200 % font).
- `docs/design/2026-11/` — design reviews.

## Licence
Apache-2.0 (see `LICENSE`).
