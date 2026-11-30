# Working plan: offline and online modes

**Status: planning only.** This revised plan supersedes the previous shared-owner-token and user-configurable URL design. An unfinished `server/main.py` prototype may exist locally from that earlier design but is not included in this documentation commit; it does not implement this plan and must not be deployed as the requested service. Implementation, deployment instructions and verification are still to be completed.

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

1. **Android app:** mode selection and account UI; local Room storage; a sync repository for online accounts; encrypted storage for session credentials; account-specific key and bot management; admin approval UI. Offline mode must not start network work, including previously queued work.
2. **HTTPS entry point:** Tailscale Funnel terminates HTTPS at the fixed host. Route namespaced requests such as `/api/notepad/v1/` to the notes service. Reserve a separate namespace for a future cash service; do not assume that service exists.
3. **Notes service:** maintain users, pending registrations, securely hashed passwords, sessions, roles, notes, calendar entries, key/bot configurations, and delivery records. Every request must authorize against the authenticated user; admin-only operations require a server-verified admin role. Never trust a client-supplied user ID or admin flag.
4. **Storage and secrets:** back up server data securely, encrypt bot tokens and provider secrets at rest with a key stored separately from the database, and restrict server file permissions. Notes and calendar encryption and backup protections must be documented accurately. Do not log credentials, authorization headers, token-bearing URLs or sensitive data.
5. **Sync:** define a versioned protocol for per-user records, stable IDs, offline edits while signed in, deletions/tombstones, retry, and conflicts. Preserve edits rather than silently overwriting across devices. Separate data by mode and account so offline data or another user's data is never silently uploaded or displayed. Specify an explicit user-confirmed import path if offline data is later moved online. Make sync status and errors visible.
6. **Scheduled reports:** a server-side scheduler uses each bot owner's calendar and configured time zone, sends to each chat separately, and records delivery attempts. Document retry, duplicate and downtime behavior; do not run multiple scheduler instances against the same database without coordination.

## Security and onboarding decisions

- Bootstrap the first administrator securely during server installation; do not ship a default password or a public registration endpoint that grants administrator status.
- New registrations are pending by default. The administrator can inspect and approve or reject them in Settings; unapproved users cannot access online data. Include tests for privilege escalation and cross-user access.
- Specify password policy, password hashing, session expiration, sign-out/revocation, throttling and protection against account enumeration. Protect credentials in transit and at rest. Funnel is publicly reachable: HTTPS alone is not authentication.
- The fixed Funnel hostname is not a secret. Validate its HTTPS origin and prevent authorization headers or credentials from being forwarded on redirects to another origin.
- Document an explicit administrator password-change procedure in **instructions for hermes**, including a safe local recovery/reset procedure if the admin loses the password, how sessions are invalidated, and how to avoid exposing the password in shell history or logs. No such procedure is implemented yet.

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

## Progress

- [x] Initial plan created and restaurant reference archive inspected.
- [x] Plan revised for fixed Funnel URL, offline/online modes, per-user accounts and administrator approval.
- [ ] Replace old shared-token server prototype with the new architecture.
- [ ] Implement and test mode selection, accounts, per-user sync, bot/key management and admin controls.
- [x] Draft `instructions for hermes.md` as a build-and-deployment handoff, including admin password change and recovery requirements; commands that depend on the unimplemented server must be finalized after implementation.
- [ ] Run available checks and document deployment limitations.
