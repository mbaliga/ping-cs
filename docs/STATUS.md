# Status

Ladder: `code-complete` → `verified` → `ready-for-owner-review`. On-device behaviour is owner-verified only
(`docs/VERIFICATION.md`).

| Date | WP | Ladder | Evidence |
|---|---|---|---|
| 2026-11-03 | WP0 land + threading + toolchain | code-complete | Merged fonebrew / porting-plan / store-listings branches; Kotlin 2.1.20, KSP 2.1.20-2.0.1, Room 2.7.1, SDK 36; blocking I/O on injectable IO dispatcher (`MainThreadNetworkTest`); Keystore `KeystoreCredentialStore` replaces security-crypto; `SingleSendSiteTest`; Play client/repository tests. |
| 2026-11-03 | WP1 multi-project | code-complete | Room v2 + `MIGRATION_1_2` validated by Room itself (`RoomRobolectricTest`) and by a JVM replay against the exported schema JSONs (`MigrationTest`); per-project clustering and project-scoped ids (`ProjectIsolationTest`); one `SyncWorker` fans out over every project's sources. |
| 2026-11-03 | WP2 reply governance | code-complete | `ReplyGovernanceTest`: 350 cap, quota guard, append-only reply log, developer-comment ingest, edit diff, checkpoint skip. `NEEDS-DEVICE-VALIDATION`: one real reply. |
| 2026-11-03 | WP3 email | code-complete | `ImapClientTest` (scripted socket server), `MimeParserTest`, `MailPollRepositoryTest` (routing, Inbox fallback, threading, dedupe), Gmail REST + PKCE tests. `NEEDS-DEVICE-VALIDATION`: real mailbox; Gmail redirect scheme. |
| 2026-11-03 | WP4 AI | code-complete | `AiTest`: suggestions are PENDING-only and change nothing until Accept; provider clients vs fake servers; versioned prompts; draft post-filter. `NEEDS-DEVICE-VALIDATION`: ASOM / cloud. |
| 2026-11-03 | WP5 export + UI | code-complete | `ExportConformanceTest` (networknt vs the ratified schema; byte-identical re-export); Hyle theme; glyph+label marks (`MarksTest`). **Not done:** Roborazzi screenshot tests (see below). |
| 2026-11-03 | WP6 release lane | code-complete | Icon (adaptive + monochrome), `versionName 1.0.0`, env-var signing, R8 release assembles, CI uploads debug APK and tag-gated release APK, `docs/VERIFICATION.md`. `OWNER-ACTION-NEEDED`: signing keystore + `CORE_SUBMODULE_TOKEN`. |

## Deviations from BUILD-SPEC (and why)

- **Export validation at runtime** is an in-app invariant check (`IssuesManifestBuilder.validate`); full JSON-Schema validation
  (networknt) runs in tests only, to avoid shipping Jackson + an unverified R8 path to a phone.
- **Quota guard** is a persisted fixed-window counter per package/method, not a token bucket (same limits, simpler to prove).
- **Roborazzi screenshot tests** were not added (no emulator/Compose screenshot infra in this environment). The glyph+label rule is
  enforced by `MarksTest` instead.
- **Gmail OAuth** uses the redirect `com.asoc.ping:/oauth2redirect`; Google may demand the reversed-client-id scheme for
  Android client types. Unverified until a real consent flow runs.
- Licence: kept Apache-2.0; `claude/asystemofcells-redesign-s6yv4c` (PolyForm) left unmerged pending the owner's call (spec §2.2).
- Debug builds embed the exported Room schema JSONs as assets (needed by Room's migration test under Robolectric); release does not.

## Brief-driven stages (docs/EXECUTION_BRIEF.md)

| Date | Stage | Ladder | Evidence |
|---|---|---|---|
| 2026-11-29 | Stage 0 land and align | verified (CI green) | D1 = `com.asoc.ping`. Merged rename, keyboard-shortcut and design-docs branches; shared-libraries at `6da7796` (crash-recovery 1.8.0, `com.asystemofcells:crash-recovery`, default reset policy untouched); CLAUDE.md amended rule 1; README added; CI already runs on pull requests. CI: https://github.com/mbaliga/ping-cs/actions/runs/46259242076 (unit tests, lint, assemble all green); merged as PR #19. |
| 2026-11-29 | Stage 1 first run | verified (CI green) | CI: https://github.com/mbaliga/ping-cs/actions/runs/46260175285 (merged as PR #20). `FirstRunPolicy` routes fresh installs to the guided path and configured installs to Home; guided project → GitHub (token check + repo picker) → IMAP mailbox (optional routing filter) → first sync; `source_health` table (Room v3, `MIGRATION_2_3` replayed in `MigrationTest` and validated by Room in `RoomRobolectricTest`); Settings "Source health" with glyph+label state and plain-words last error; empty states name the next action. Tests: `FirstRunTest`, `SourceHealthTest`. `NEEDS-DEVICE-VALIDATION`: the whole flow on a phone. Gmail stays in Settings as optional. |
| 2026-11-29 | Stage 2 answer and escalate | verified (CI green) | CI: https://github.com/mbaliga/ping-cs/actions/runs/46261029156 (merged as PR #21). Three confirmed outbound sites: Play reply, GitHub issue comment (`GitHubWriteClient.postComment`), GitHub issue creation (`createIssue`), all reached only through `ReplySender` from `ReplyViewModel.confirmAndSend` / `CreateIssueViewModel.confirmAndCreate`; two-step request → dialog → confirm (`ConfirmGate`), the dialog shows destination, exact text and a public/private line, a failure leaves the signal FAILED and nothing retries without a new confirmation. `reply_log` gains `destination` (Room v4, `MIGRATION_3_4`). Email: `MailHandoff` opens the mail app with recipient, subject, `In-Reply-To` and body and logs `HANDED_OFF`; Ping sends no mail. Incident view shows each signal's origin and reply channel; "Create GitHub issue" from an incident. Tests: `GitHubWriteClientTest` (body, headers, 401/403/404/422, rate limit, no token), `ReplySenderTest` (no dispatch without confirm, exact text, one log row, no retry), `OutboundSitesTest` (exactly three sites; replaces `SingleSendSiteTest`), `ReplyChannelTest`, migration tests 3→4. Full local run: 144 tests, 0 failures, lint and assemble clean. `NEEDS-DEVICE-VALIDATION`: a real comment and a real created issue; whether the mail app keeps `In-Reply-To`. |
| 2026-11-29 | Stage 3 reports from his own apps | code-complete (CI link added when green) | `ReportRecognisers` reads the crash-recovery report, the `:feedback` draft and the `diag/2` Markdown report out of mail, tolerating quoting, forwarding and truncation, and extracts app, version, device and exception or verdict; a recognised report stays an EMAIL signal (the ratified export schema is untouched) with a `report` object and, for crashes, `reportAnchor` = app/package + exception class + top app frame in its metadata; `ClusteringEngine` groups equal anchors deterministically and never merges signals with different anchors by text. PREVIEW crashes and ordinary mail stay plain. Fixtures are the shared-libraries repo's own (`specs/fixtures/*.json`, `docs/samples/SAMPLE_REPORT_*.md`) in `app/src/test/resources/fixtures/reports/`. Tests: `ReportRecognisersTest` (all fixtures, truncated and forwarded copies, twenty copies of one crash -> one incident in any order, a later copy joins an open incident, re-ingest mints no second signal, a reply joins the report signal). Full local run green. `NEEDS-DEVICE-VALIDATION`: a real report mailed from a debug build. Attachments are not read: only the mail body. |

### Deviations from the brief (Stage 2)
- The "no send without the confirm step" proof is a JVM test on `ReplySender` with MockWebServer (`ReplySenderTest`), not a Robolectric one: the logic is Android-free, so it runs without the framework. `OutboundSitesTest` additionally asserts no screen can reach a send function.
- "Exactly three sites" is enforced by named site functions plus an allow-list of every HTTP write call in `src/main` (the other writes are OAuth token exchanges and the user-triggered AI provider calls).
