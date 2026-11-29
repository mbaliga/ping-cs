# Ping (csapp) — Execution Brief (functional readiness)

Repository: `mbaliga/csapp`. Product name: Ping. Assessed 29 Nov 2026 from every remote branch. Existing spec: `BUILD-SPEC.md` (WP0–WP6, all code-complete). Commit this file as `docs/EXECUTION_BRIEF.md`.

## 1. Goal

The owner runs support for all his apps from his phone. In practice:

1. A fresh install walks him to a first project with GitHub issues and a support mailbox connected.
2. Issues, support mail and (once an app is live on Play) reviews arrive in the background and cluster into incidents per project.
3. Crash, feedback and diagnostics reports that users share from his apps are recognised and read as structured signals, not raw mail.
4. He can answer where the person wrote: Play review reply, GitHub issue comment, or an email reply handed to his mail app — each only after he confirms the exact text.
5. An incident can become a GitHub issue in the right repo, which is how it reaches Fonebrew and its agent.
6. A signed build upgrades in place.

## 2. Where the code actually is

- `main` (4 Nov, PR #15) is the real head: about 6k lines across 80 Kotlin files, 24 test files (about 2k lines), `versionName 1.0.0`, `applicationId com.mbaliga.csapp`, minSdk 26, target 36.
- **Built and unit-tested:** multi-project Room v2 with a validated migration; GitHub issue polling (since + ETag); Play reviews (service-account auth, quota guard, 350-character cap, append-only reply log); Play monthly-report backfill; IMAP and Gmail (PKCE) ingest; deterministic clustering with merge/split; AI suggestions that stay PENDING until accepted (ASOM, local server and five cloud presets); `issues-manifest.v1.json` export checked against its schema; Keystore credentials; background `SyncWorker`; env-var release signing.
- **Never run on a phone.** All 14 rows of `docs/VERIFICATION.md` are unticked. There are no instrumented tests.
- **Only one outbound path exists:** `PlayReviewsApiClient.sendReply`. GitHub issues and mail can be read but not answered.
- **No on-ramp and no README.** A fresh install opens on an empty Home.
- **Export has no consumer:** Fonebrew's import of the manifest is recorded as not wired.
- **Unmerged work:**
  - `claude/default-store-listings-u991hc` — the rename to Ping, new icon, package and `applicationId` `com.asoc.ping` (131 files).
  - `claude/multi-platform-porting-plan-nnvjug` — hardware-keyboard shortcuts and a standalone send-site checker (7 files).
  - `claude/sharp-dirac-rhtv5w` — six home-screen widgets, a new DAO and poll-health tracking (63 files, +6.4k lines).
  - `design/four-lens-review` — `docs/design/2026-11/` (rooms UX, on-device intelligence, model catalogue), docs only.
- **Stale shared-library wiring:** the submodule is pinned at `4a8b0a3` and the build depends on `dev.aarso:crash-recovery:1.5.0`; the shared repo is now `com.asystemofcells`, crash-recovery 1.8.0.
- **Known risk:** the Gmail OAuth redirect scheme is unverified, and Google's rules for Gmail read scopes on an unverified app may make that path impractical outside the owner's own account. IMAP with an app password is the dependable path.

## 3. Rules that stay, and the one that changes

Rules 2–10 in `CLAUDE.md` stand unchanged: AI suggests and never decides; clustering is deterministic; `sourceKey` is identity; export is user-initiated; no telemetry; credentials only in Keystore; permissive licences only; colour never carries meaning alone; report with the ladder.

**Rule 1 becomes a small closed set instead of one site.** Nothing reaches a user or a public tracker without the human confirming the exact text in a dialog. The permitted outbound sites are exactly: Play review reply, GitHub issue comment, GitHub issue creation. Each has one function, reached only from one `confirmAndSend`-style view-model method, each writes the append-only reply log, and `SingleSendSiteTest` is replaced by a test that asserts the set is exactly these three. Email replies are not sent by Ping: it opens the user's mail app with recipient, subject, `In-Reply-To` and the drafted body filled in, and records the hand-off.

Rule 11 (do not rename) is lifted for the Ping rename only, once D1 in section 6 is answered.

## 4. Stages

**Stage 0 — land and align.** After D1: merge the Ping rename (using the chosen ID), then the keyboard-shortcut branch, then the design docs. Bump the shared-libraries submodule to current `main` and move to `com.asystemofcells:crash-recovery`; check the 1.6–1.8 changes and keep the default reset policy. Update `CLAUDE.md` for the rename and the amended rule 1. Add `README.md`. Make CI run on pull requests as well as `main`.
Done when: `./gradlew testDebugUnitTest lintDebug assembleDebug` is green on `main` in CI and the installed app is called Ping.

**Stage 1 — first run.** A fresh install opens on a guided path: create a project (name, optional Play package) → connect GitHub (fine-grained PAT with the exact permissions listed; then pick the repo from a list instead of typing) → add a mailbox (IMAP with app password first, Gmail second, clearly optional) → first sync with visible progress. Every empty state names the next action. Settings shows per-source health: last success, last error in plain words.
Done when: tests prove fresh installs route to first run, configured installs do not, and a failed credential shows its error on the source row.

**Stage 2 — answer and escalate.** Add GitHub issue comment and "Create issue from incident" under the amended rule 1: confirm dialog with exact text and destination repo, a clear "this will be public" line for public repos, append-only log, failure state that needs human attention, no retry without a new confirmation. Add the email reply hand-off. In the incident view, show where each signal came from and which reply channel it supports.
Done when: MockWebServer tests cover comment and create (body, headers, 401/403/404/422, rate limit); the send-site test asserts exactly three sites; a Robolectric test proves no send can be dispatched without the confirm step.

**Stage 3 — reports from his own apps.** Add recognisers for the three report formats the constellation already produces and users share by mail: the crash-recovery report, the `:feedback` draft, and the diagnostics Markdown report (`diag/2`). Read the formats from the Shared-Libraries-asoc repo (`crash-recovery/`, `feedback/`, `docs/DIAGNOSTICS_MODULE_SPEC.md`, `docs/samples/`) and use its sample files as fixtures. A recognised report becomes a signal with app, version, device and exception or verdict fields extracted; the clustering anchor for crashes is app + exception class + top app frame, so twenty copies of one crash become one incident. Unrecognised mail stays plain mail.
Done when: fixture tests for each format pass, including a truncated and a forwarded copy, and re-ingest never mints a second signal.

**Stage 4 — device pass and release lane.** Add the owner checks in section 5 to `docs/VERIFICATION.md`. Keep the existing R8 and env-var signing; produce a debug APK on every `main` push and a release APK on tags when secrets exist. `versionName 1.1.0`.

**Later, in this order:** merge the widgets branch (rebased on the rename, with its migration re-validated); Roborazzi screenshots; a Models screen that points at ASOM rather than bundling a runtime; rooms layout per `04-ROOMS-UX.md`; Fonebrew manifest import on the Fonebrew side.

## 5. Owner checks

1. Install; the first-run path appears and the app is named Ping.
2. Create a project for one real app; paste a GitHub PAT; pick its repo; issues arrive.
3. Add the support mailbox by IMAP; mail arrives; a reply to an existing thread joins its signal.
4. Mail yourself a crash report from one of your debug builds; it appears as a crash signal with app and version filled in. Send it twice; one incident.
5. Comment on a test issue: the dialog shows the exact text; after Send it is on GitHub; the reply log has one row.
6. Create an issue from an incident in a test repo.
7. Reply to a support mail: your mail app opens with everything filled in.
8. Leave the phone for an hour with 15-minute sync; new items arrive unopened.
9. Force a crash in the debug build; the recovery screen appears on relaunch.
10. Play reviews and Gmail sign-in: run only once an app is live on Play and you want Gmail; report the exact error if consent fails.

## 6. Owner decisions (do not act on these without an answer)

- **D1 application ID.** The rename branch uses `com.asoc.ping`. The constellation rule recorded elsewhere is `com.asystemofcells.*` for new apps, which gives `com.asystemofcells.ping`. It cannot change after the first public release. Stage 0 waits on this.
- **D2 licence.** Apache-2.0 (current) versus the PolyForm branch.
- **D3 branch cleanup.** `ccr-*`, `agent/*`, `apk-testbuild`, `claude/github-storage-cleanup-*`, `claude/repo-status-overview-2c0rgm`, `claude/fonebrew-development-clzu43` and, after Stage 0, the merged branches.

## 7. Session protocol

One stage per session, one PR per stage into `main`. Gate: `./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain`. Commit exported Room schemas with every entity change and add a tested migration; no destructive fallback. Append a row to `docs/STATUS.md` with the ladder level and CI run URL. Do not stop between stages to ask whether to continue; stop only for a section 6 decision, a new dependency outside the permissive-licence rule, or a gate that fails three times for a reason you cannot explain.

Kickoff: *"Read `docs/EXECUTION_BRIEF.md`, `CLAUDE.md` and `docs/STATUS.md`. Do Stage 0 and open its PR; if CI is green continue to Stage 1."*
