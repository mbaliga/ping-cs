# csapp (product name: Ping) — working notes (≤40 lines)
Phone-first support console: ingests Play reviews, GitHub issues, support email per project; clusters deterministically; AI *suggests*; human confirms every send; exports `issues-manifest.v1.json`.

## Hard rules (see BUILD-SPEC.md §1)
1. Nothing reaches a user or a public tracker without the human confirming the exact text in a dialog (amended; `docs/EXECUTION_BRIEF.md` §3). The permitted outbound sites are exactly three: Play review reply (`PlayReviewsApiClient.sendReply`), GitHub issue comment, GitHub issue creation. Each is one function, reached only from one `confirmAndSend`-style view-model method, and writes the append-only reply log. Ping never sends email: it hands a drafted reply to the user's mail app and records the hand-off. `OutboundSitesTest` asserts the set is exactly these three; sends go through `ReplySender`, reached only from `ReplyViewModel.confirmAndSend` and `CreateIssueViewModel.confirmAndCreate`.
2. AI suggests, never decides (PENDING suggestions only; user taps Accept). No auto-reply, ever.
3. Clustering is deterministic (`AnchorIdGenerator`). 4. `sourceKey` is identity.
5. File export only, user-initiated. 6. Don't read Assay output. 7. No telemetry; creds only in Keystore.
8. Permissive licences only (no JavaMail). 9. Colour never carries meaning alone (glyph + label).
10. Report with the ladder: code-complete / verified / ready-for-owner-review; on-device = NEEDS-DEVICE-VALIDATION.
11. Product name is **Ping**, applicationId/package `com.asoc.ping` (renamed from `com.mbaliga.csapp`, never published). Internal identifiers stay `csapp` on purpose: repo/Gradle root name, DB `csapp.db`, prefs/keystore names, and the hub-contract `producer.app` = `csapp` (an external contract). Product name lives in `app_name` only.

## Build
- `export ANDROID_HOME=/opt/android-sdk LANG=C.UTF-8; ./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain`
- JDK 17+ ; AGP 8.9.1, Gradle 8.14.3, Kotlin 2.1.20, KSP 2.1.20-2.0.1, Room 2.7.1, compile/target SDK 36, minSdk 31 (Hyle's floor).
- Submodules (`git submodule update --init`): `shared-libraries` (crash-recovery) and `hyle-design-system` (Hyle: `com.asystemofcells:hyle`, composited via `includeBuild`).
- UI is Hyle: colours from `LocalHyleColors` / `MaterialTheme` (mapped from Hyle in `CsAppTheme`), type is Hyle Grotesk; no colour literals outside `ui/theme/PingTokens.kt`. Ping's rules 9/10 still hold over Hyle's "no status words": every state is glyph + word.
- UI is rooms (`ui/rooms/`, `docs/design/2026-11/04-ROOMS-UX.md`); every send confirms in `ReviewSheet` with `HoldToConfirm`. Screenshots: `./gradlew recordRoborazziDebug` to re-record, CI runs `verifyRoborazziDebug`.
- All blocking I/O goes through `withContext(io)`; repos take an injectable `CoroutineDispatcher`.
- Room schemas are exported to `app/schemas/` — commit them with every entity change.
- Release plan, feedback kind and linked issues live in `PlanStore` (prefs JSON, `data/plan/`), not Room. Linked-issue state is a GET only.
- No Android SDK in the session? Push a commit whose message contains `[record-goldens]`; CI re-records goldens and commits them back.
