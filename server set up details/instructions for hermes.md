# Instructions for Hermes: Notepad server and Tailscale Funnel

## Read this first

This is a **build-and-deployment handoff**, not a claim that the new server is ready. The requested account system, administrator approval, per-user sync, mode selection, and new Settings screens have **not yet been implemented**. An earlier shared-token `server/main.py` prototype may exist in the local workspace but is not included in this documentation commit: **do not deploy it for this design**, expose it through Funnel, or assume its database is compatible with the new service.

First implement and test the service and Android changes described below. Replace the explicitly proposed command names and examples with the actual commands and configuration supplied by that implementation before asking the owner to deploy it. Do not invent a successful deployment or say synchronization works until it has been tested end to end.

The owner builds the APK by downloading the repository ZIP and opening the **repository root** in Android Studio. `server set up details/` is documentation/server material only; it is not included in `settings.gradle.kts`, so do not add it as an Android module or make the Android build depend on a running server.

## 1. Goal and boundaries

The fixed public HTTPS origin is:

```text
https://kk.tail86341f.ts.net/
```

It is a public Tailscale Funnel endpoint, **not** proof of identity. HTTPS protects traffic in transit, but the app service must authenticate and authorize every protected operation. No user-configurable server URL belongs in the app Settings. Never embed an administrator password, server bearer token, bot token or model-provider API key in the APK or source tree.

- **Offline mode:** no sign-in, no server requests, sync, or backup. Data remains on the installed device. Warn users that uninstalling or losing that device can lose it. Queued work from an earlier online session must not run in offline mode.
- **Online mode:** a user signs up, waits for an administrator to approve the request, then signs in. Their notes and calendar synchronize between their authorized devices. Account data and locally stored offline data are separate; switching modes or accounts must never silently upload, delete, overwrite or display data belonging to another account. Offer import only as an explicit, confirmed future action.
- **Admin:** only an administrator sees the Settings admin panel, but the server must independently check admin permissions on every admin API call. Admins approve or reject pending registrations.
- **Keys and bots:** online Settings supports multiple named OpenRouter and NVIDIA NIM keys, and Telegram bots with a token, an associated key, and multiple chat IDs. Bots send daily updates of the owner's 24-hour calendar. State clearly if the associated provider key is saved but not actually used to generate an AI summary.
- **Cash app:** independent and not yet built. Do not merge, deploy or expose the restaurant reference backend. In particular, the inspected reference archive contains default credentials and overlapping `/api` routes. Reserve a separate future namespace and independently review that app's authentication first.

## 2. Proposed layout

```text
Android devices: offline Room / online Room + account-specific sync queue
                     | HTTPS, authenticated online mode only
                     v
https://kk.tail86341f.ts.net/  (Tailscale Funnel on the correct server)
                     |
                     v
loopback HTTP gateway / notes service
  /api/notepad/v1/...  -> Notepad account + sync API, port 127.0.0.1:8000
  /api/cash/...        -> reserved for a future independent service; not enabled
                     |
                     +-- database (users, records, versions, pending registrations)
                     +-- encrypted per-user provider/bot credentials
                     +-- scheduler and per-chat delivery records -> Telegram HTTPS
```

The gateway may initially route only the notes namespace, or the notes service may be the sole root target if it rejects all unrelated paths. When another service is actually ready, introduce routing deliberately without changing or breaking the notes API. Test exact URL-path forwarding rather than assuming a proxy removes or preserves a prefix.

Keep the backend listening on loopback. Keep secrets outside the checkout and Android ZIP. Use a dedicated OS service account and separate production database, configuration, and encryption key. Notes/calendar contents may be readable on the server unless application-level encryption is actually implemented; say so explicitly to users.

## 3. Implement before deployment

### 3.1 Identity and authorization

1. Implement a user table with unique account identifiers, a normalized unique username, password hash, role, approval state and account creation time. Use a maintained password-hashing library with Argon2id or another suitable adaptive password hash and unique salts. Never store or log passwords.
2. Implement signup, login, session refresh/logout as applicable, and session expiry/revocation. Registration always creates a pending, non-admin user. Login and all protected APIs must reject pending, rejected, disabled and unauthenticated accounts. Use generic errors where practical to reduce account enumeration, rate-limit authentication and signup, and limit request sizes. Avoid logging credentials.
3. Bootstrap the first admin through a local-only, interactive command that reads a password without echo or shell arguments. Do not provide default credentials or an unauthenticated public admin-creation route. Refuse to create a second bootstrap admin accidentally. Document how subsequent admins are created if that feature is implemented.
4. Add authenticated admin endpoints to list pending requests and approve or reject them. The server checks the admin role for every operation, regardless of which buttons the Android UI displays. Decide and document how rejected requests can be retried.
5. Separate authorization from authentication. Derive the owner from the authenticated session, never from a user ID provided by the client. Test account A against all of account B's note, calendar, key and bot IDs, and test ordinary users against every admin endpoint.
6. Restrict redirect handling in the Android HTTP client so credentials and authorization headers are never forwarded to a different origin. Keep tokens in Android Keystore-backed storage, clear/revoke them on logout and secure account changes, and handle expiry without silently switching users.

### 3.2 Sync and mode separation

1. Design a versioned `/api/notepad/v1/` contract before implementing client or server. Include stable record IDs, authenticated ownership, versions or change cursors, local pending mutations, retries, tombstones and conflict responses. A server-side transaction must preserve the relation between acknowledged writes and the returned cursor.
2. Do **not** treat a full-device snapshot as a replacement for a user's entire dataset. It could delete newer records from another device. Detect concurrent edits and preserve both versions or explicitly ask the user to resolve them; document the exact rule. A deletion must propagate as a tombstone, not as a missing item in an old snapshot.
3. Store local offline records separately from online account data. Partition online storage and pending jobs by account. Never upload offline records automatically upon sign-in. Avoid showing the previous account's cached data after a different user signs in. Ask for confirmation before any import, reset or destructive operation.
4. Retry transient failures without losing pending writes; show pending, last-successful and error states. Ensure switching to offline mode cancels/blocks network work, including scheduled retries, and restarting the app does not restart it until online mode is explicitly selected.
5. Specify exactly what sync includes. At minimum: note text/tags/drawing data and calendar entries. Current note media are device-local URI references; do not claim photos or videos sync until their bytes, permissions, limits and restore flows are implemented and tested. Existing library and study data also require explicit implementation before claiming they sync.
6. Define secure credential/session storage and cache behavior for online use without connectivity. Plan a Room migration that preserves existing data, with tests for upgrading installed APKs.

### 3.3 Provider keys, Telegram bots, and reports

1. Online Settings must offer **Manage API keys**: list provider and name; add provider (`OpenRouter` or `NVIDIA NIM`), name, and secret; remove or replace a key. Support several keys per provider. Never return stored secrets in list or detail responses.
2. **Manage bots** lists the user's bots and supports add/remove/update. Adding requires a Telegram token, an existing key belonging to that same user, and one or more numeric Telegram chat IDs. Do not permit one user to reference another user's key or bot. Mask or omit tokens when listing bots.
3. Encrypt bot tokens and provider keys at rest using a key stored separately from the database, with OS permissions restricting access. Keep encrypted data, decryption key and backups under the owner's control. Do not claim database encryption for notes unless it is implemented. Never expose token-bearing Telegram URLs in logs or errors.
4. Implement a persistent server-side schedule with a documented configurable time and IANA time zone; default to `Asia/Kolkata` only if the owner accepts it. Use the bot owner's calendar entries for the applicable local day. Track delivery per bot, chat and date, handle restart and retry, bound message sizes, and make failed deliveries visible to the owner. Network ambiguity can still cause duplicates; document that exact-once Telegram delivery is not guaranteed.
5. Telegram users must start the bot in their private chat, or add it to the intended group with appropriate permissions. Explain how to obtain the chat ID through an approved method without publishing the bot token. An API key association alone does not mean AI-generated text is being used; implement provider calls only if required and document provider/model, costs and data sent to it.

### 3.4 Verification gates

Before any public exposure, automate tests for signup approval, disabled/pending accounts, password hashing, session revocation, admin role checks, cross-user isolation, key encryption and secret redaction, unauthorized bot/key access, sync races and deletions, per-account cache isolation, offline network blocking, Android upgrade/migration, and scheduler retry/restart behavior. Test with two online users and at least two devices for one user. Also test a fresh offline install without any server. Record actual Android build, emulator/device and server test results in the plan.

## 4. Server preparation (Linux example)

These steps assume a Debian/Ubuntu-style machine that the owner controls and that will stay powered on. Adapt package installation for another operating system. Commands in this section are for the **server machine**, not the Android phone or Android Studio.

1. Confirm backups are available and obtain the owner's permission before modifying an existing server or Tailscale configuration. Determine what already uses this node and port 443. Don't stop or replace existing services without approval.
2. Install a supported Python 3, virtual environment tooling, SQLite tooling and Tailscale as required by the final server's documented prerequisites. Obtain Tailscale from its official installation instructions: <https://tailscale.com/download/linux>. Install updates and configure a firewall. Verify Tailscale is connected:

   ```sh
   tailscale version
   tailscale status
   tailscale funnel status
   ```

   On the intended server, confirm the node's actual Tailscale DNS name is exactly `kk.tail86341f.ts.net`; ownership of that name and the tailnet cannot be inferred from this repository. If it differs, stop and resolve it with the tailnet owner; do not change the fixed app origin silently.
3. Enable MagicDNS and HTTPS certificates in the tailnet if required, and make sure the node is permitted to use Funnel in the tailnet policy. An authorized Tailscale administrator may need to approve the change. Funnel requirements and current commands: <https://tailscale.com/docs/features/tailscale-funnel> and <https://tailscale.com/docs/reference/tailscale-cli/funnel>.
4. After implementation, install the **completed** server files from this repository in a dedicated directory, create an isolated virtual environment, and install only the finalized pinned dependencies. Do not run the existing prototype. Use a dedicated unprivileged account; allow only it to write its data directory. Store secrets in restricted files outside the source directory and backups; no credentials in Git, service arguments, logs, or the Android project. Follow the actual installation instructions delivered with the finished server.
5. Create the encryption key using the implemented setup utility; save a protected, recoverable copy separately from the database. Loss of the key makes encrypted secrets unrecoverable. Never create a new key over an existing installation without a tested rotation/re-encryption process. Document the actual key-generation command once the server is implemented.
6. Create the first admin using the completed local interactive bootstrap command. Check that it reads the password without echo, that only a local authorized operator can run it, and that it refuses unsafe reinitialization. **The command does not exist yet; Hermes must implement and document it.**
7. Install the completed application as a systemd service (or equivalent) under the dedicated user. It should listen only on `127.0.0.1:8000` or a documented loopback gateway port, load its restricted configuration safely, start at boot and restart on failure. Run exactly the scheduler topology supported by the implementation; do not run multiple workers that each send the same reports. Provide the real unit file, paths and commands with the final server; do not copy the prototype into production.
8. Before enabling Funnel, check the local service and authentication using the **actual documented endpoint**. Confirm that unauthenticated requests for private data are denied and that no secrets are printed. Avoid sending test passwords or tokens in command-line arguments, shell history, or logs.

## 5. Publish using Tailscale Funnel — only after the security gates pass

Funnel exposes the selected listener publicly. Inspect `tailscale funnel status` and `tailscale serve status` first. A listener/port may already serve other paths: changing it can affect those services. Do not run `reset` or overwrite existing configuration without understanding the impact and obtaining approval. For multiple services, use an explicitly reviewed gateway or path configuration and verify all paths exposed on that listener; do not assume that mounting a single path makes unrelated paths private.

If port 443 is unused and the completed, reviewed gateway/service is listening locally on port 8000, the basic **example** is:

```sh
# Run on the correct Tailscale server only, after reviewing existing configuration.
sudo tailscale funnel --bg 8000
sudo tailscale funnel status
```

Follow the prompts and current Tailscale CLI documentation. Background Funnel configuration persists across reboots until disabled. Verify the status reports `https://kk.tail86341f.ts.net/` and the expected loopback target. Tailscale manages HTTPS at the node; never distribute private certificates or disable TLS validation in the app. If there are existing routes, use a reviewed gateway or appropriately scoped mapping instead of blindly running this example.

From an external network, verify the certificate and expected public endpoint using the actual documented health route, then confirm protected endpoints reject unauthenticated access. Do not put secrets in a URL or paste tokens into shared output. Test sign-in and sync in the app only after the new API and app are built. If exposure is incorrect, stop and follow the current CLI's instructions for disabling the **specific** listener; avoid a broad reset that affects unrelated services.

## 6. Administrator password change and recovery

These procedures are **requirements for the service implementation**, not existing commands.

### Normal password change

1. The signed-in admin opens the implemented account security screen and chooses **Change password**. Require the current password and a new password; apply the server's documented password policy.
2. The server verifies the current password, writes an adaptive salted hash in a transaction, and invalidates existing sessions/refresh tokens according to the documented policy. Require a fresh login on all devices if sessions are invalidated.
3. Confirm the old password is rejected and the new password works. Never print, log, share, or store either password in plaintext.

### Lost password: local recovery

1. Only a trusted server operator should access the machine's console or authenticated administrative shell. Verify the target installation and admin username; back up the database first.
2. Hermes must implement a **local-only interactive admin reset utility** that reads the new password twice using no-echo input, verifies that the named account is an administrator, updates its hash atomically and revokes all of that account's existing sessions. Do not accept the new password as a CLI argument, environment variable, URL or shell command. There must be no public unauthenticated reset endpoint.
3. Run the actual utility once it exists, sign in with the new password, and verify old sessions and the old password are rejected. Record only that a reset occurred, not the password.
4. If the server encryption key is lost, resetting the admin password does **not** recover encrypted bot or API keys; restore the correct key from secure backup or replace those secrets.

## 7. User onboarding and operational verification

After implementation and deployment:

1. Build and install the updated Android APK from the repository root. Confirm offline mode works without sign-in or network requests.
2. Choose online mode and sign up. In the admin account, open Settings → Admin panel and approve the pending user. Verify login is rejected before approval and works afterward. Test rejection and non-admin access too.
3. Sign in on two devices as the same user. Add, edit and delete notes and calendar entries on both; include simultaneous edits and a temporary disconnection. Check the resulting records, conflict behavior and status indicators. Sign in as a second user and verify neither account can see or alter the other's data.
4. Add named provider keys and a bot in the first user's Settings. Provide valid Telegram chat IDs; start the bot or add it to the group. Verify the configured time zone and daily report time, test multiple destinations using a documented test function if implemented, and review delivery errors without revealing secrets. Do not imply a model provider was called unless it really was.
5. Switch accounts and modes and verify data separation and offline network isolation. Explicitly test logout/session revocation and loss of network.

## 8. Backups, updates, rollback, and troubleshooting

- **Backups:** back up the actual database consistently using the database engine's supported online backup method or by stopping writes first. Include required configuration and delivery state. Store the encryption key separately in a protected backup and test a restore in an isolated environment. Never upload unencrypted backups to a public repository. Server backups do not back up offline-only device data.
- **Updates:** back up first; read migration notes; install reviewed dependencies; test schema migrations and compatibility with installed APK versions before restarting. Preserve the old release and database backup. Follow the completed service's actual upgrade instructions.
- **Rollback:** stop the service, restore the matching application version and compatible database/key backups together, then verify sessions, sync and scheduler state. Restoring an old database may discard changes made since the backup: warn the owner and obtain consent. Schema migrations are not automatically reversible.
- **Diagnostics:** inspect `tailscale status` and `tailscale funnel status`, the actual systemd service status and redacted service logs, loopback binding, HTTPS certificate, DNS name and the deployed API's documented health endpoint. A 401 may be expected on a protected endpoint; DNS/TLS errors differ from application authentication errors. A pending user must be approved by an admin. For failed Telegram messages, verify bot membership, numeric chat IDs, time zone, schedule, outbound connectivity and redacted delivery status.
- **Incident response:** disable the affected listener or service as appropriate, revoke compromised user sessions and provider/bot credentials, rotate keys using the implemented process, review backups and logs without exposing secrets, and notify affected users. Disabling Funnel affects public access but does not itself revoke app credentials.

## 9. Completion checklist for Hermes

- [ ] Replace the old shared-token prototype; remove or clearly mark obsolete files and document any migration.
- [ ] Implement/test user accounts, registration approval, role enforcement and session lifecycle.
- [ ] Implement/test safe multi-device per-user notes/calendar sync and strict mode/account separation.
- [ ] Implement/test Settings management for multiple provider keys, Telegram bots, chat IDs and admin approvals.
- [ ] Implement/test scheduler, encryption, interactive bootstrap and admin password-change/recovery.
- [ ] Supply actual service files, finalized commands, configuration template, backup instructions and versioned API contract; update this guide to replace proposed steps with verified ones.
- [ ] Test Tailscale routing on the owner's actual machine without disrupting other services.
- [ ] Verify Android Studio APK build; test with real devices and two accounts; record remaining limitations in `PLAN.md`.
