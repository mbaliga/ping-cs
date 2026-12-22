# On-device verification checklist (owner-run)

Everything below is **NEEDS-DEVICE-VALIDATION**: CI proves the logic with fakes and mock servers, not your
phone, your Play account or your mailbox. Tick each row on the RedMagic and fill the result.

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| 1 | Install | Sideload `csapp-debug.apk` (or the signed release) | Opens to Home; no crash-recovery screen | ☐ |
| 2 | Project + GitHub poll | Projects → New → add `owner/repo`; Settings → GitHub token; Home → pull down | Issues appear as incidents with ◉ | ☐ |
| 3 | Play poll | Settings → service-account JSON; project → Play package; pull down | Reviews appear with ★; existing Play-Console replies show as sent | ☐ |
| 4 | IMAP poll | Settings → Add mailbox (IMAP, app password); project → Mail filter; pull down | Mail appears with ✉; replies join the same signal; unmatched mail goes to Inbox | ☐ |
| 5 | Gmail OAuth | Settings → Add mailbox (Gmail, your OAuth client ID) → Sign in with Google | Browser consent returns to csapp, toast "Gmail connected", next sync pulls mail. **Risk:** Google may require the reversed-client-id redirect scheme for Android clients; if consent fails with `redirect_uri_mismatch`, report the exact error. | ☐ |
| 6 | One reply | Open a Play review → Reply → type → Review & send | Dialog shows exact text; after Send, Play Console shows the reply; reply log has one row | ☐ |
| 7 | Edit reply | Same review → Edit reply | Dialog shows old-vs-new diff; Play shows the replaced text | ☐ |
| 8 | AI (ASOM) | Settings → AI → ASOM → Test; open an incident → Run triage | Suggestion shows ◉ On-device badge; nothing applied until Accept | ☐ |
| 9 | AI (cloud) | Settings → AI → a cloud provider + key → Test | Suggestion shows ◌ Cloud badge with provider and model | ☐ |
| 10 | Export | Project → Save file… and Share to Fonebrew; export twice with no changes | Both files byte-identical; named `issues-manifest.v1.json` | ☐ |
| 11 | Fonebrew import | Import the file in Fonebrew Core (**Core's import UI is not wired yet** — blocked until it is) | Import preview lists the issues | ☐ blocked |
| 12 | Crash recovery | Debug builds only: force a crash, relaunch | Recovery screen with the trace; then normal launch | ☐ |
| 13 | Dark/light + 200 % font | System settings | Readable; every severity/status has glyph + word | ☐ |
| 14 | Background sync | Settings → Sync → 15 min; leave the phone online | New items arrive without opening the app | ☐ |
| 15 | Widgets render | Long-press home → Widgets → Ping: add all six; resize each from 2×1 to 4×3+ (`docs/widgets.md`) | One-line / small / medium / large layouts switch cleanly, also at 130 % and 200 % font; glyph + word everywhere; no reviewer names, addresses or review/mail text | ☐ |
| 16 | Widget taps never send | Tap a Replies row, an incident row, a project row | Lands on the reply screen / incident / Home with that project; nothing is sent until you confirm in the dialog | ☐ |
| 17 | Widget redraws | Pull to refresh; acknowledge an incident; let a source fail; wait past midnight | Widgets update within seconds; Sync status shows ✕ / ◌ Stale; the other widgets say "◌ Stale · …" when sync lapses; Today resets at midnight | ☐ |

## Desktop mode / keyboard (owner-run)

**NEEDS-DEVICE-VALIDATION.** Nothing here is compiled or run in CI against a window manager. Run on a device or
desktop-mode display with a hardware keyboard (for example the RedMagic with an external display, or ChromeOS).

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| D1 | Freeform resize | Open csapp in a freeform / desktop window; drag the edges, then rotate or snap | Window resizes without restart or crash; state kept | ☐ |
| D2 | 840 dp cap | Widen the window past about 840 dp | Content stays one centred column 840 dp wide; no stretched rows | ☐ |
| D3 | Esc | On an incident: Esc; in a cardinal room: Esc | Back one screen; from a cardinal room, back to the Inbox; in the Inbox nothing happens | ☐ |
| D4 | Ctrl+, | Press Ctrl+, from any room or screen | The Settings room (south) opens | ☐ |
| D5 | Ctrl+1…4, Alt+arrows | Ctrl+2, Ctrl+3, Ctrl+4, Ctrl+1; then Alt+↑ and Alt+↓ | Projects, Incidents, Replies, Inbox; Alt+↑ opens Incidents, Alt+↓ returns to the Inbox | ☐ |
| D6 | Ctrl+N | Press Ctrl+N from any room | Opens the new-signal screen | ☐ |
| D7 | No send by keyboard | On the reply screen press Enter, Ctrl+Enter, Esc | Nothing is sent; the dialog's Send button remains the only way | ☐ |

## Owner checks for 1.1.0 (execution brief §5)

**NEEDS-DEVICE-VALIDATION.** None of these have been run on a phone. Do them in order on a real device; for any failure write down the exact on-screen text.

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| N1 | Fresh install, first run | Uninstall any older copy; install the new APK; open it | The guided first-run path appears and the launcher/app name is **Ping** | ☐ |
| N2 | Project, GitHub, repo list | Create a project for one real app; paste a fine-grained token (Issues: Read and write, Metadata: Read); pick its repo from the list | The token is accepted only if GitHub accepts it; issues arrive after the first sync; a wrong token shows "GitHub rejected the token…" on the step and on the Settings source row | ☐ |
| N3 | Support mailbox by IMAP | Add the support mailbox (server, port, username, app password); sync; reply to an existing thread from another account | Mail arrives; the reply joins its signal; a wrong password shows "The mail server rejected the username or app password." on the source row | ☐ |
| N4 | Crash report from your own app | Force a crash in one of your debug builds; mail the shared crash report to the mailbox; sync. Send the same report a second time (also try forwarding it) | A crash signal appears with app and version filled in and the top app frame shown; the second copy and the forward join the **same incident** | ☐ |
| N5 | Feedback and diagnostics reports | Mail a `:feedback` draft and a diagnostics (`diag/2`) report | Each shows as a Feedback / Diagnostics report with app, version, device and (diagnostics) the verdict and failing rows | ☐ |
| N6 | Comment on a GitHub issue | Open a signal from a **test** issue → Comment… → type → Review & send… | The dialog shows the destination, the exact text and the public/private line; after Send the comment is on GitHub; the reply log has exactly one row with the comment URL | ☐ |
| N7 | Create an issue from an incident | Open an incident in a test project → Create GitHub issue… → Review & create… | The dialog shows the repo, the exact title and text; the issue exists in the test repo; the log row stores its URL; no review or mail text was copied in | ☐ |
| N8 | Failed send needs attention | Revoke the token (or use a read-only token) and try N6 | "Not sent … Needs your attention"; the signal shows a failed reply state; nothing retries until you review and confirm again | ☐ |
| N9 | Reply to a support mail | Open a mail signal → Reply by email… → Open in mail app | Your mail app opens with recipient, subject (Re: …) and the drafted body filled in; Ping sends nothing; the reply log has a HANDED_OFF row. Note whether the app kept the In-Reply-To header (view the sent message's headers) | ☐ |
| N10 | Background sync | Settings → Sync every 15 minutes; leave the phone for an hour; mail yourself a test message and open an issue meanwhile | New items arrive without opening the app | ☐ |
| N11 | Crash recovery | In the debug build force a crash; relaunch | The recovery screen appears on relaunch; Continue returns to the app | ☐ |
| N12 | Play reviews and Gmail sign-in | Only once an app is live on Play and you want Gmail: add the service-account key and a Play package; try Gmail sign-in | Reviews arrive and a reply works; if Gmail consent fails, record the exact error (see row 5) | ☐ |
| N13 | Upgrade in place | Install the signed release APK, add a project and mailbox, then install a later signed build with a higher versionCode over it (no uninstall) | The app keeps its projects, mailbox and credentials and opens on Home, not first run | ☐ |

## Rooms (C1, owner-run)

**NEEDS-DEVICE-VALIDATION.**

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| R1 | Compass | Tap each compass cell | Each room opens; the cell you are in is filled; every cell shows its word | ☐ |
| R2 | Back to origin | Open any cardinal room; press system Back | Back to the Inbox; Back again leaves the app | ☐ |
| R3 | Header swipe | Drag the room title right, left, down, up from the Inbox | Projects, Replies, Incidents, Settings; dragging the other way returns | ☐ |
| R4 | Overview | Pinch two fingers together on the Inbox; also tap "− Overview" | Pulse opens; Back returns | ☐ |
| R5 | Restore | Open Replies → Sent; rotate; then background the app and kill it from Developer options | Still on Replies → Sent | ☐ |
| R6 | TalkBack | Turn on TalkBack; use the custom actions menu on any room | "Go to <room>" for every other room and "Overview of the week" on the Inbox | ☐ |
| R8 | Hold to send | Reply to a test review/issue → Review & send → tap Send briefly, then hold it | A tap or short press sends nothing; holding ~0.6 s closes the ring, the phone confirms with a haptic, and it is sent once | ☐ |
| R9 | First public send | First ever send | The sheet shows the full "who can see this" note; later sends show it behind ⓘ | ☐ |
| R7 | 200 % font | Display size and font to max | Every room readable; compass words fit or truncate cleanly | ☐ |

## Guidance, links, notifications (C2, owner-run)

**NEEDS-DEVICE-VALIDATION.**

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| N-1 | Guidance | Settings → Guidance → Expert; open a reply with an AI draft; then switch to Guide | Expert: explanations are ⓘ chips that open on tap, the draft sits behind "Show suggested draft"; Guide: all inline | ☐ |
| N-2 | Deep link | `adb shell am start -a android.intent.action.VIEW -d "ping://incident/<an incident id>"` | The incident opens; Back returns to the Inbox | ☐ |
| N-3 | Notifications | Settings → Sync → Notify me (allow the permission); sync every 15 min; send yourself a test mail and open a test issue | One notification per app; the lock screen shows only "N new signals"; tapping opens the incident or the Inbox; nothing is announced twice | ☐ |
| N-4 | Notifications off | Turn it off | No further notifications | ☐ |

## Models room (C3, owner-run)

**NEEDS-DEVICE-VALIDATION.**

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| M-1 | ASOM not running | Settings → Models → Check ASOM with ASOM closed | "✕ ASOM is not running on this phone…" | ☐ |
| M-2 | ASOM running | Start ASOM's server with one model; Check ASOM; tap the model | It is listed with ◉; "Now drafting with ◉ On this phone · ASOM · <model>"; an AI draft on a reply shows the on-device badge | ☐ |
| M-3 | Catalogue fit | Open the Catalogue on the RedMagic | The recommended model is marked; fit marks match the phone's memory | ☐ |

## Credibility features (C4, owner-run)

**NEEDS-DEVICE-VALIDATION.**

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| K-1 | Macro | Reply to a review → tap the "Fixed in release" macro with no release yet | `{version}` and `{changelog}` stay visible and flagged; Review & send is disabled until you fill them | ☐ |
| K-2 | Reply to all | On an incident with 2+ unanswered signals → Reply to all open → Save drafts | Each signal has its own draft in Replies → Drafts; nothing was sent; each sends on its own hold | ☐ |
| K-3 | Release close | Project → add release 1.2.1 → Close incidents… → pick two → Resolve and draft | Both incidents resolved; drafts with 1.2.1 and the notes; nothing sent | ☐ |
| K-4 | Translation | A review in another language | The original text is the review; "Translation (Google Play)" appears beside it | ☐ |
| K-5 | Spike alert | With notifications on, threshold 2 within 24 h, receive two 1★ reviews | One "▼ 2 low ratings for <app>" notification; not repeated on the next sync | ☐ |
| K-6 | Snooze | Long-press an Open line in the Inbox | It disappears with "Snoozed for a day"; "◌ 1 snoozed" shows; it returns after a day | ☐ |

## Release plan, issue links, feedback kind (1.3.0)

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| P-1 | Plan a release | Projects → an app → Release plan: type 1.3.0, Save; Pull up two incidents, Push one back | Next shows two, Later one, each with its demand line; order stays the same after a sync | ☐ |
| P-2 | Ship | Ship 1.3.0… → keep both → Ship, resolve and draft | Both incidents Resolved; drafts in Replies → Drafts; nothing sent; Next is empty; 1.3.0 is in Releases | ☐ |
| P-3 | Link and follow an issue | Thread → Link issue `owner/repo#n` of an open test issue; close it on GitHub; pull to sync | Mark goes ◉ Open → ◎ Closed; "Resolve incident" appears | ☐ |
| P-4 | Hyle lenses | New project, Merge into…, Close with release, and any Review & send | Each opens as a Hyle lens; tapping outside cancels; hold-to-send still needs the full hold | ☐ |
