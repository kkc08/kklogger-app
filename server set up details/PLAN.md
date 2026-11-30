# Working plan: offline and online modes

**Status: initial implementation, not production-verified.** The earlier shared-owner-token prototype has been replaced by an account-based server and matching initial Android integration. GitHub Actions ran unit tests and built the debug APK for earlier Android revision `69f2345`: https://github.com/kkc08/kklogger-app/actions/runs/46400267947. Commit `92308eb` passed the Android unit tests and debug APK build with the later foreground-sync and phone-report changes: https://github.com/kkc08/kklogger-app/actions/runs/46410545083. Physical devices, deployed Funnel and actual Telegram delivery have not been tested. See the Hermes guide for deployment instructions and security limitations.

## Product requirements

- The app has two explicit modes:
  - **Offline:** no login is required. Notes, calendar and other local features operate only on the installed device, with no server connection, backup or synchronization. Provide a clear indication that uninstalling the app or losing the device can lose these data.
  - **Online:** sign-in is required. Synchronize each user's data across that user's authorized devices through `https://kk.tail86341f.ts.net/`. Provide sign-in and sign-up; registration requires admin approval before the new user can sign in.
- The Funnel URL is an app configuration fixed for this deployment, not an editable Settings field. Do not embed passwords, access tokens, bot tokens or provider API keys in the APK.
- Settings in online mode includes **Manage API keys**, **Manage bots**, and, only for administrators, **Admin panel**. The server, not the app UI, must enforce all authorization.
- Support multiple named OpenRouter and NVIDIA NIM keys, including multiple keys from the same provider. Adding a key asks for provider, name and secret. Users manage their own keys; never return stored secret values to the app after creation.
- A user can list, add and manage their Telegram bots. Adding a bot asks for its token, the associated API key and one or more Telegram chat IDs. Each bot sends a daily summary of that user's 24-hour calendar entries to its configured chat IDs. Define the report time and time zone in the implementation and instructions; prevent duplicate delivery where possible and make failures visible without exposing tokens. If AI-generated summaries are not implemented initially, explicitly say the associated key is stored but not used to generate the summary.
- The restaurant cash app is an independent, not-yet-created project. Do not merge it into this repo or expose its existing reference backend. Leave a clean future routing boundary so independently secured services can share the same Funnel host later.

## Proposed architecture

1. **Android app:** mode selection and account UI; local Room storage; version-aware online synchronization; in-memory session credentials; account-specific key and bot management; admin approval UI. Offline mode must not start network work, including previously queued work.
2. **HTTPS entry point:** Tailscale Funnel terminates HTTPS at the fixed host. Route namespaced requests such as `/api/notepad/v1/` to the notes service. Reserve a separate namespace for a future cash service; do not assume that service exists.
3. **Notes service:** maintain users, pending registrations, securely hashed passwords, sessions, roles, notes, calendar entries, key/bot configurations, and delivery records. Every request must authorize against the authenticated user; admin-only operations require a server-verified admin role. Never trust a client-supplied user ID or admin flag.
4. **Storage and secrets:** back up server data securely, encrypt bot tokens and provider secrets at rest with a key stored separately from the database, and restrict server file permissions. Notes and calendar encryption and backup protections must be documented accurately. Do not log credentials, authorization headers, token-bearing URLs or sensitive data.
5. **Sync:** define a versioned protocol for per-user records, stable IDs, offline edits while signed in, deletions/tombstones, retry, and conflicts. Preserve edits rather than silently overwriting across devices. Separate data by mode and account so offline data or another user's data is never silently uploaded or displayed. Specify an explicit user-confirmed import path if offline data is later moved online. Make sync status and errors visible.
6. **Scheduled reports:** one explicitly enabled Android phone queues a direct Telegram message at Kerala midnight for the prior day using its local online calendar. The server must not send; document encrypted phone tokens, permission, retry, duplicate, offline, sync and downtime limits.

## Security and onboarding decisions

- Bootstrap the first administrator securely during server installation; do not ship a default password or a public registration endpoint that grants administrator status.
- New registrations are pending by default. The administrator can inspect and approve or reject them in Settings; unapproved users cannot access online data. Include tests for privilege escalation and cross-user access.
- Specify password policy, password hashing, session expiration, sign-out/revocation, throttling and protection against account enumeration. Protect credentials in transit and at rest. Funnel is publicly reachable: HTTPS alone is not authentication.
- The fixed Funnel hostname is not a secret. Validate its HTTPS origin and prevent authorization headers or credentials from being forwarded on redirects to another origin.
- The initial server implements interactive bootstrap and local admin reset, plus authenticated password change. The Hermes guide documents their commands and session revocation. Further recovery and security review remain necessary.

## Files and delivery plan

1. Keep this plan updated as work proceeds. Record concrete decisions, checks and remaining gaps, not private reasoning.
2. Replace the earlier prototype with the user-account-based server and its required files under `server set up details/`. The folder is not included as a Gradle module and must not interrupt opening or building the Android app in Android Studio.
3. Create `server set up details/instructions for hermes.md`: step-by-step server prerequisites, installation, configuration, first-admin creation, secure password change and recovery, database and secret-key backups, service startup, Funnel routing, registration approval, bot setup, verification and troubleshooting. Include update and rollback steps and explicitly distinguish commands for the server from Android Studio steps.
4. Implement Android offline/online mode selection, sign-up/sign-in, account-specific sync and Settings management. Keep existing local data safe during migration and mode/account changes. Remove or clearly distinguish legacy account/admin/Hermes functionality that uses incompatible endpoints.
5. Add server and Android tests: authentication/approval, role enforcement, per-user isolation, sync conflict and deletion behavior, offline network isolation, multiple devices, secret handling, bot scheduling, and admin password reset. Verify the Android build and document any device or integration tests not performed.
6. Update the README and changelog to describe what is actually implemented and how to build the APK without deploying the server.

## Investigation already completed

- Reviewed `batch (2).zip` from the linked branch. Its restaurant reference backend uses FastAPI/SQLite, broad `/api/*` routes, a Telegram bot and default credentials. It is not safe to expose unchanged. It was inspected as context only; the cash project remains independent.
- Existing app stores notes and calendar locally in Room and has older optional account endpoints. It has no implemented multi-user sync protocol. No Android SDK/JDK was available during the initial repository review.

## Automatic account restoration: discovery phase

- User reports Hermes deployed an earlier package at `/opt/notepad-server` with data under `/var/lib/notepad`, encryption key under `/etc/notepad`, and the Notepad service listening on port 8003 behind the existing Funnel route. This is a user-provided report, not independently verified; the later upgrade prompt has not been run. Preserve the actual configuration and do not assume port 8000.
- User now requests saved AI keys and other account data to load automatically on login without re-entry. Clarify which data and bot credentials should synchronize and what security tradeoffs the user accepts before designing changes. Previous never-return-secrets and phone-only-key decisions may need revision; do not promise restoration of secrets that were only stored on a lost phone and never uploaded.
- The user requested questions before the final Hermes prompt. After answers: update this plan, implement the agreed behavior, test and review twice, update the standalone server package and guides, and push current branch changes before giving Hermes a final migration prompt. Do not include credentials in repository files or the prompt. Reported admin password was exposed in chat; advise the owner to rotate it interactively without disclosing the replacement.

## Phone-only AI and search revision

- User confirmed only AI chat, API calls and search move to the Android phone; server remains responsible for accounts, approvals and sync. User chose to run the search engine on the phone, not use a public search instance.
- Use an independently installed SearXNG in Termux bound to phone loopback with JSON enabled. App contacts only loopback for search and fixed HTTPS provider endpoints directly for chat; never use the existing server chat endpoint. Android cannot host a full search index, so SearXNG still queries external engines. Explain Termux setup, Android background limits, security and no confirmed device test.
- Existing provider secrets cannot be retrieved from the server: require re-entry and store per-account copies using Android Keystore encryption; add phone-key management and remove local copies when keys are removed. Keep online-only behavior and avoid secret leakage, unsafe redirects or silent search fallback.
- Remove the server-side chat/search endpoint and SearXNG server setup from the current package; tell Hermes to inspect actual installed state, back up and ask permission before changes, preserve accounts/data/Funnel and stop a server search instance only if it is identified and no other application uses it. Provide a copy-ready Hermes prompt.
- Implement and test phone request building, key isolation, failure reporting and two bug-review passes; update documentation and ZIP, build if possible, then commit and push to this branch.

## AI chat feature plan (superseded by phone-only revision above)

- Add an online-only AI Chat tab with an explicit choice among the account's existing OpenRouter/NVIDIA keys, a model choice, conversation context and clear loading/error states. Keep offline mode network-free.
- Use an authenticated, user-scoped server endpoint to decrypt the selected key only on the server and call a fixed provider endpoint. Do not expose secrets, leak upstream errors, follow redirects with authorization, or log prompts/credentials. Validate and bound messages and upstream responses.
- Add an explicit web-search option with source links and disclose the search provider, external data sharing, possible usage charges and failures; never claim a web search occurred when it did not. Confirm the search approach before implementation if it requires a new service/key.
- Add tests for ownership, providers, validation, search behavior, upstream errors and secret redaction; perform two bug-review passes; run server tests and an Android build where possible. Update the Hermes guide, README, changelog and standalone ZIP. Existing deployments need an upgrade; no remote deployment is implied.

## Progress

- Phone-only verification: 5 server tests, 3 standalone phone policy tests and Android unit tests/debug APK build passed for `dee80f7` in GitHub Actions run 46416630258. No physical-device, Termux/SearXNG, provider, Telegram or real server integration test has been performed.
- Phone-only AI/search implementation: Android calls only fixed HTTPS AI provider endpoints with phone-keystore secrets and contacts SearXNG at phone loopback. New key creation sends metadata only; old server-side secrets are preserved. Server `/chat` and server-side search code were removed. Phone SearXNG is a separate experimental Termux install, not bundled or tested.
- Phone revision bug review 1: kept credentials out of search requests, blocked AI redirects/proxies and exposed only loopback HTTP; retained prior server secrets rather than destructively migrating them. Fixed key-refresh cleanup racing with a newly added phone key.
- Phone revision bug review 2: preserved failed prompts, reject unsafe source URLs and implicit online models, mask key entry and bound upstream responses; documented Android loopback impersonation, process lifetime, provider billing, legacy compatibility and unverified Termux/native dependency risk.

- AI chat verification: 7 server tests passed including mocked AI and search; Android unit tests and debug APK build passed for `8f260a6` in GitHub Actions run 46414328084. Real AI providers, SearXNG, Android device and deployed server have not been tested.
- AI chat bug review cycle 1: bounded and redacted upstream calls, disabled redirects/proxies, enforced key ownership and explicit search failures, and removed invalid leading assistant context when trimming long chats.
- AI chat bug review cycle 2: prevented duplicate tap/key-refresh requests, prohibited implicit OpenRouter :online model suffixes, filtered unsafe result links, and clarified that some providers may have their own web access. Added mocked authentication, isolation, provider, failure and search tests; actual deployment/device/integration checks remain open.
- AI chat: user requested a free search service. Use a separately installed private SearXNG instance on loopback, with JSON enabled, no additional search API key. It queries external engines and may be blocked/rate-limited; search errors must be explicit. Both AI providers use the same search path, and AI provider charges may still apply. Hermes must install/configure the service; do not expose it through Funnel.

- Phone verification: 27 standalone Kotlin checks and 4 server tests passed; commit `92308eb` passed Android unit tests and built the debug APK in GitHub Actions run 46410545083. No physical-device or real Telegram test.
- Phone bug review cycle 1: corrected report cancellation on offline/sign-out and kept the schedule across ordinary process death; removed a bot locally immediately after server deletion, even if refreshing fails.
- Phone bug review cycle 2: reschedule after alarm-permission changes when Settings opens, disable reporting if refreshed bots are missing phone tokens, and keep only recent encrypted delivery receipts. Added timezone boundary tests and a server no-scheduler test; physical-device verification still required.
- Phone implementation: added Keystore-encrypted per-account bot tokens/receipts, an opt-in Kerala-midnight alarm and network-constrained WorkManager sender, and removed the legacy server scheduler. Existing bots require token re-entry; existing servers require an actual upgrade/restart.
- New request: move Telegram sending to one explicitly enabled Android phone, at midnight Asia/Kolkata for the calendar day just ended. Disable the legacy server scheduler by default to prevent two senders. Require Android setup, locally protected bot tokens and clear warnings about exact-alarm permission, connectivity, force-stop, multiple phones and retry/duplicate limits. Existing deployments must be upgraded; no remote server has been changed.
- Current feature cycle: added automatic foreground synchronization for online notes/calendar, visible status, retry backoff, and manual conflict review. Background/process-death sync, media transfer, and unimplemented integrations remain incomplete.
- Bug review cycle 1: guarded note/calendar edits and deletions against concurrent sync; blocked server history rollback and required review before remote deletion of notes with device-only images; fixed calendar date rollover.
- Bug review cycle 2: added bounded JSON responses, malformed/duplicate server-record validation, cancellation checks and retry backoff; expanded focused policy/timing tests. The pure Kotlin test harness passed 24 checks and server tests passed. Full Android build, device, network, and real server integration tests are still required.
- Current Android work: conflict review, focused sync-policy tests, and local data-loss fixes. Note drafts and active study state now survive activity recreation in memory; deletion asks for confirmation; OCR newline/resource handling, captured video cancellation, study break accounting, and coroutine state capture were corrected. Process death can still lose unsaved drafts or active study sessions. No server API changes.
- Implementation started: prepare a self-contained, account-based server and matching Android integration. The earlier shared-token prototype will be replaced. Server deployment remains dependent on the owner/Hermes and on successful security verification.
- [x] Initial plan created and restaurant reference archive inspected.
- [x] Plan revised for fixed Funnel URL, offline/online modes, per-user accounts and administrator approval.
- [x] Replace old shared-token prototype with initial per-user server, local admin utility, systemd unit and tests.
- [x] Implement initial Android modes, signup/login, per-user notes/calendar sync, bot/key management and admin controls. Added foreground automatic sync and conflict review with explicit device/server choice; drawings are not previewed. Background sync, media, book and study sync remain unimplemented.
- [x] Update Hermes setup guide with actual commands, admin password change and local reset. Package server files so Hermes does not need Git access.
- [x] Run server tests and Python syntax checks. GitHub Actions ran debug unit tests and assembled the debug APK for commit `69f2345`. Standalone sync-policy and study-timing checks also passed locally.
- [ ] Run physical-device alarm/reboot/force-stop/offline, real Funnel, real Telegram and end-to-end multi-device checks before production use.
- [ ] Complete a security review; implement safe background sync, drawing previews for conflicts, safer account/session management, scheduler delivery status, and further recovery and abuse protections.
