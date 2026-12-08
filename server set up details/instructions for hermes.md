# Instructions for Hermes — Notepad server

## What you have and what is not finished

The owner can send you the standalone **Notepad server package** along with this guide. You do not need Git or the Android project to inspect or install the server. The package contains `main.py`, `admin.py`, Python dependency lists, a test file, `notepad-server.service` and the separate experimental phone search setup guide. It contains no passwords or keys. The old shared-token prototype has been replaced by this account-based implementation; do not deploy an older copy of it.

**This is an initial implementation, not a production-ready release.** Its server API has local automated tests, and Android commit `92308eb` passed unit tests and built a debug APK in GitHub Actions (run 46410545083). Phone scheduling and foreground sync still need device tests; real Tailscale/Telegram end-to-end tests and a security review have not been performed. Do not claim it is fully working. Before exposing it publicly, review the code and complete the verification gates below with the owner. The app provides automatic **foreground** notes/calendar sync and a manual Sync now button, not background sync. The app includes a choice between device and server copies for conflicts, but drawings are not previewed. Experimental photo/video and library/study metadata sync remain under development and are not yet verified.

The Android app uses a fixed HTTPS origin, `https://kk.tail86341f.ts.net`, and an API prefix `/api/notepad/v1`. Offline mode has no login, backup or sync, and is separated from online account databases. Online signup requires admin approval. The cash app is independent, not yet built, and must not be merged into this server or exposed from its reference archive.

## 1. Architecture and security

```text
Android online user -- HTTPS --> kk.tail86341f.ts.net (Tailscale Funnel)
                                    |
                                    +--> localhost:8925 Notepad API (/api/notepad/v1)
                                            +--> SQLite database
                                            +--> encrypted provider and bot credentials
Android sender -- direct HTTPS --> Telegram (at Kerala midnight; previous day)
```

Funnel is **public**; anyone on the internet can reach exposed routes. TLS is not authentication. The server authenticates users with expiring bearer sessions, scopes records, keys and bots to the signed-in user, and enforces admin privileges server-side. Admin approval is required before sign-in. Passwords use Argon2; password change or local reset revokes the account's existing sessions. The server stores hashes of session tokens. It has a basic **global, in-memory** limit of 30 login/signup/password-change attempts per minute, not a full abuse-prevention system; this can be exhausted by an attacker. Rate limiting resets on restart and is not shared between processes. Arrange a security review and stronger perimeter protections before public deployment.

The work-in-progress server encrypts AI keys and bot tokens with a separate Fernet key and provides an authenticated per-account secret restore endpoint. A server or account compromise can expose these secrets. **Notes, calendar, usernames, bot names and chat IDs are not encrypted in the database.** Protect the machine, database, logs and backups accordingly. Ordinary lists omit secrets; the dedicated account-scoped restore endpoint returns them over HTTPS to authenticated sessions. The assigned model-provider key is **not used** to generate the daily message; the message is a plain calendar list. There is no AI integration in this server.

The work-in-progress app stores the session token (not the password) in Android Keystore-backed encrypted preferences and validates it with the account server when the app restarts. An expired or revoked session requires sign-in again; a network outage offers retry or separate offline mode. Automatic sign-in has not been tested on a real device. Settings sign-out revokes the current server session; exiting to mode selection clears the phone's copy but does not revoke the server session, which expires after seven days. An administrator password reset revokes all their sessions.

## Existing deployment and requested port

The owner reports that the current Notepad service uses **127.0.0.1:8003**, and requests migration to **127.0.0.1:8925**, not ports 8000, 8001, 8002 or other nearby ports used by other services. Confirm the current listener and verify that 8925 is free before proposing a change. Keep the working service and Funnel route untouched until the owner approves the migration, backups and rollback. Inspect existing Funnel/Serve configuration carefully; do not reset or overwrite unrelated/shared listeners. If 8925 is occupied or the required route cannot be changed without affecting another service, stop and ask the owner. The example below is for a new installation and must not be run blindly over the existing deployment.

This work-in-progress package includes experimental secret restoration, book-view note placement, library/study metadata, and initial photo/video transfer code. The new Android app checks the server capability before syncing; older servers cannot safely sync book placement. Older Android versions cannot overwrite or delete organized notes on the updated server. Do not roll back to older server code against newly organized records without a reviewed compatibility plan. Media transfer and recovery are not verified on devices or end-to-end; storage lifecycle and security reviews are incomplete. Earlier commit `6da25d8` passed Android unit tests and debug APK build in run 46425852788, but that result does not validate the later media work. **Do not deploy this WIP as the final requested upgrade.** Wait for full testing, review and a new migration plan.

## 2. Before installing

1. Get the server package from the owner and extract it on the intended server. The package should contain the files listed above; never use a random older prototype. Do not extract untrusted archives as root.
2. This guide assumes Debian/Ubuntu, systemd and a server that remains on. Adapt for other systems. You need administrator access to the host, Python **3.10 or newer**, `python3-venv`, `pip`, network access to PyPI, and Tailscale installed and connected. Install prerequisites according to your OS's official documentation. The owner must control this machine and its tailnet.
3. Check existing services and ask permission before changing anything. In particular, do not replace an existing port 8925 service or alter an existing Funnel listener blindly:

   ```sh
   tailscale version
   tailscale status
   tailscale serve status
   tailscale funnel status
   sudo ss -ltnp | grep ':8925' || true
   ```

   Verify the Tailscale DNS name of **this machine** is exactly `kk.tail86341f.ts.net`. If it is not, stop and ask the owner; the Android app is fixed to that name. Enable MagicDNS and HTTPS certificates and the node's Funnel permission if needed. Tailscale's official references: <https://tailscale.com/docs/features/tailscale-funnel> and <https://tailscale.com/docs/reference/tailscale-cli/funnel>.
4. The following example assumes port 8925, `/opt/notepad-server`, `/var/lib/notepad`, `/etc/notepad`, and a new service account `notepad` are free. If any already exist, stop and adapt the service unit and every command consistently. Do not overwrite another service or its files.

## 3. Install and initialize on the server

The commands below are **server terminal commands**. They are not Android Studio commands. Replace `PACKAGE_DIR` with the actual extracted package directory, which contains `main.py`; do not type the literal placeholder. Run from a trusted shell as an administrator with `sudo` access. Read and review the code and commands first.

```sh
# Example only: set this to the directory where you extracted the package.
cd PACKAGE_DIR

# Create a dedicated account and directories, only if they do not already exist.
sudo useradd --system --user-group --home-dir /var/lib/notepad --shell /usr/sbin/nologin notepad
sudo install -d -o root -g root -m 0755 /opt/notepad-server
sudo install -d -o notepad -g notepad -m 0700 /var/lib/notepad /etc/notepad
sudo install -m 0644 main.py admin.py requirements.txt requirements-test.txt test_server.py /opt/notepad-server/

# Install dependencies as root-owned application code, not in the checkout.
sudo python3 -m venv /opt/notepad-server/.venv
sudo /opt/notepad-server/.venv/bin/pip install -r /opt/notepad-server/requirements-test.txt
cd /opt/notepad-server
# Tests use a temporary database and key, not the production data below.
/opt/notepad-server/.venv/bin/python -m unittest -v test_server
```

Do not proceed if tests fail. For a production environment, install and update reviewed, pinned dependencies under your organization's policy. `requirements-test.txt` includes the runtime dependencies plus test-only HTTPX.

Create the encryption key and first administrator **interactively**. These commands use the same paths as the included systemd unit. They do not accept a password argument; enter it at the no-echo prompt. Choose your own username and a unique password of at least 12 characters. Replace `YOUR_ADMIN_USERNAME` with a username containing 3–64 ASCII letters, digits, dots, dashes or underscores. Never put a password in the command line, environment, shell history, chat, source control, or logs.

```sh
cd /opt/notepad-server
sudo -u notepad env NOTEPAD_DB=/var/lib/notepad/notepad.db NOTEPAD_KEY_FILE=/etc/notepad/encryption.key /opt/notepad-server/.venv/bin/python admin.py init-key
sudo -u notepad env NOTEPAD_DB=/var/lib/notepad/notepad.db NOTEPAD_KEY_FILE=/etc/notepad/encryption.key /opt/notepad-server/.venv/bin/python admin.py bootstrap-admin --username YOUR_ADMIN_USERNAME
```

`init-key` refuses to overwrite an existing key. The bootstrap command refuses if an administrator already exists. Keep a protected backup of the key **separately** from the database: without it encrypted bot/API secrets cannot be recovered. Do not generate a replacement key over an existing installation. If the bootstrap fails because a username exists, inspect the situation rather than deleting the database.

Install and start the included unit after reviewing it. It runs one process, listens on `127.0.0.1:8925`, and stores data in the paths above. **This version does not send Telegram reports.** An older deployed version will continue its old 21:00 server scheduler until explicitly upgraded and restarted, or stopped. Before enabling the phone sender, coordinate with the owner, back up the database and encryption key, replace the server files with this package, install the updated unit, and restart the existing service. Verify the running process is the new code; changing the repository alone does not update a deployment. Do not replace the database or regenerate its key.

```sh
# First return to the actual extracted package directory.
cd PACKAGE_DIR
sudo install -m 0644 notepad-server.service /etc/systemd/system/notepad-server.service
sudo systemctl daemon-reload
sudo systemctl enable --now notepad-server.service
sudo systemctl status notepad-server.service --no-pager
curl --fail http://127.0.0.1:8925/api/notepad/v1/health
```

After a separately approved deployment, verify that the chosen Notepad unit and Tailscale are enabled to start at boot, and that the approved Funnel configuration persists after reboot. The unit uses `Restart=on-failure`; that alone does not enable boot startup. Do not change units, routes or reboot the existing machine without separate approval. Test recovery first in an isolated environment. SQLite requests full-sync commits, but hardware, filesystem, power loss, insufficient disk space and backup failures can still cause loss; keep independent, encrypted and tested backups. The experimental Android session restore requires the app to be opened and online; it has not been device-tested. Synchronization only runs while the app is open, and a powered-off phone may miss its Telegram report.

Expected local health response identifies `notepad` and version `1`. A private endpoint should return 401 without credentials:

```sh
curl -i http://127.0.0.1:8925/api/notepad/v1/records
```

The service disables Uvicorn access logs to avoid exposing credentials. Do not enable debug logs or log Authorization headers, request bodies, Telegram token-bearing URLs or passwords. Do not expose the loopback port directly through the firewall.

## Phone-only AI Chat and search: server migration

The latest APK sends AI requests directly from Android and uses an experimental SearXNG installation in Termux **on the same phone**. Do not install SearXNG on this server for Notepad. The phone procedure is in `phone-search-setup.md` in the package; it has not been tested on a device. Android unit tests and the debug APK build passed for commit `dee80f7` (GitHub Actions run 46416630258). The updated server no longer has a `/chat` endpoint; it accepts encrypted-at-rest AI secrets for restoration by the account. Old Android versions relying on server `/chat` are incompatible with this change. AI secrets are encrypted on the server and phone; existing empty server entries cannot be restored. Do not delete keys or bots automatically.

For an existing installation, **first inspect the actual running service, versions, data paths, Funnel configuration and any SearXNG instance**, then explain the proposed changes and get owner approval. Back up and verify the existing database and encryption key before upgrading; preserve all users, sessions, records, bots, API-key entries, admin access and Funnel routes. Install reviewed updated server files and dependencies and restart the service. Do not bootstrap a new administrator, reset passwords, recreate the database or regenerate the encryption key. If an older server-side SearXNG or chat service was installed for Notepad, identify it and its users before proposing to disable it; do not stop or remove a shared service without explicit approval. Verify updated endpoints and that server `/chat` is absent, and rerun tests. Nothing here implies a remote system has already been changed.

## 4. Tailscale Funnel — after security review

First inspect both `tailscale serve status` and `tailscale funnel status`. If port 443 or the root path already serves anything, **do not overwrite or reset it**. Plan a reviewed gateway or path routing arrangement with the owner and verify path forwarding; publishing a listener can expose other paths on it. Keep the future cash app separate and unexposed until independently implemented and reviewed.

If the HTTPS listener is unused, the API is running on localhost:8925, the security review is complete, and the owner approves public access, the current Tailscale CLI supports this example:

```sh
sudo tailscale funnel --bg 8925
sudo tailscale funnel status
```

Verify the resulting URL is `https://kk.tail86341f.ts.net/` and the target is the intended loopback service. Tailscale provisions HTTPS; never disable certificate validation. Test from outside the tailnet:

```sh
curl --fail https://kk.tail86341f.ts.net/api/notepad/v1/health
curl -i https://kk.tail86341f.ts.net/api/notepad/v1/records
```

The first should identify the service and the second should return 401. A public health endpoint is intentional. See the official Funnel documentation for the exact command to disable the specific listener on your installed CLI; do not use a broad reset that disrupts unrelated services.

## 5. Sign-up, approval, syncing, AI chat and bots

Once the updated APK is built and the server is deployed and tested:

1. Choose **Online mode**, sign up with a username and password, and wait for approval. A pending user cannot sign in. Sign in as the bootstrap admin, open **Settings → Admin panel**, and approve or reject requests. The login response intentionally gives the same generic failure for wrong credentials and unapproved accounts. Rejected registrations currently require administrator intervention in the database for re-registration; there is no re-request UI.
2. Sign in on two devices as the same user, add notes and calendar entries, and press **Settings → Sync now** on each. Sync compares local and server record versions and uses tombstones for deletions. If both sides changed a record, it leaves both versions untouched and reports a conflict. In the newer Android changes, review each conflict and explicitly choose the device or server copy; choosing one replaces the other, including drawings, which are not previewed. Re-run sync if a copy changed during review. Network failure can leave some records synced and others pending; retry. Initial online data is separate from prior offline data; there is no import action.
3. In online Settings → **Manage API keys**, add multiple named OpenRouter or NVIDIA NIM keys. In **Manage bots**, add a Telegram bot name, token, associated key and one or more comma-separated numeric chat IDs. A bot can send to multiple chats. A private-chat user must start the bot; a group must have the bot added with permission to send. Use a trusted Telegram method to obtain chat IDs, and never share the token.
4. Build the updated APK and configure **one Android phone** per account as sender. Account bot tokens are intended to restore to the phone after login; enable phone reports on one phone and allow exact alarms. At 00:00 Asia/Kolkata the phone queues a direct Telegram message with the previous calendar day from its local online database. This is a plain list, not AI. Sync changes from other devices onto the sender before midnight; there is no background calendar sync. Phone-stored tokens and receipts are Keystore-encrypted and not backed up. Check the Settings status, but confirm actual delivery in Telegram. Android and network conditions can delay delivery; exact alarms may be unavailable, and a powered-off or force-stopped phone can miss it without catch-up. WorkManager retries failures when connected, but a timeout after acceptance or enabling multiple phones can duplicate messages. Refresh Settings on the sender after remote bot changes; remote account revocation does not stop its already configured reports. Choosing offline, signing out or exiting disables reports and cancels queued work, although an in-flight request can finish. Long reports are truncated.
5. Confirm a second user cannot see or edit the first user's records, keys or bots; a non-admin must receive 403 for admin endpoints. Test sign-out and expired sessions. Check foreground automatic sync and retry; no new sync is initiated in offline mode, although an already in-flight request may finish after switching modes. Background synchronization is not implemented.

5. Open **AI Chat** in online mode, select a saved key, check the editable model ID, and send a question. Search is on by default; set up SearXNG in Termux on the phone as described in `phone-search-setup.md`, or turn the switch off. Saved account keys are intended to restore on sign-in; empty legacy entries need re-entry. The chat is in memory only, not synchronized or backed up; it is cleared when the screen session is destroyed. A changed provider/model may have different availability and cost. Retry after a timeout may incur another provider charge. Search results can be inaccurate or malicious.

## 6. Change or recover the administrator password

**Normal change:** sign in as admin, open online Settings → **Change password**, enter the current password and a new password twice (minimum 12 characters). The server changes the hash and revokes **all** sessions for that account; sign in again on each device. Verify that the old password and old sessions no longer work. Do not log the passwords.

**Lost password, local recovery:** only a trusted operator with server terminal access can reset it. First make a consistent database backup. Use the existing admin username, not a password, in the command; the new password is entered twice without echo. This changes the hash and revokes all sessions for that admin:

```sh
cd /opt/notepad-server
sudo -u notepad env NOTEPAD_DB=/var/lib/notepad/notepad.db NOTEPAD_KEY_FILE=/etc/notepad/encryption.key /opt/notepad-server/.venv/bin/python admin.py reset-admin --username YOUR_ADMIN_USERNAME
```

Verify the new password works, the old one fails, and previous sessions are rejected. This does not restore a lost Fernet key. If the key is lost, restore the original secure backup or replace the encrypted bot and provider secrets after using a tested recovery procedure.

## 7. Backups, update and recovery

- Make a **consistent** SQLite backup with the SQLite online backup API or stop the service before copying the database. Example while stopped, assuming no other database writer: `sudo systemctl stop notepad-server`; securely copy `/var/lib/notepad/notepad.db`; then `sudo systemctl start notepad-server`. Securely back up `/etc/notepad/encryption.key` **separately**. Restrict access and encrypt backups. Offline-only Android data is not in these server backups.
- Periodically test restoring a matching database and key in an isolated, non-public environment with a copy of the correct server version. A lost key cannot decrypt saved bot/provider secrets. Do not deploy older server code that starts a Telegram scheduler.
- Before upgrading: record the version and configuration, take a tested backup, review database migration and APK compatibility, stop the service, install the reviewed files/dependencies, restart and check logs and behavior. This initial release has no automated schema migration framework; don't assume future upgrades are compatible.
- For rollback, stop the service, restore a matching prior code version, database and original key, then restart and verify. Restoring an old backup loses subsequent changes; get owner approval first. If credentials leak, revoke sessions and rotate the relevant provider/bot tokens; changing the encryption key alone does not revoke external credentials.

## 8. Remaining verification and limitations

- Complete a security review, real public endpoint tests, abuse protection and access-control tests before putting private data on Funnel. Global in-memory authentication throttling is basic and denial-of-service prone; there is no email recovery, per-device token management, or audit UI.
- Run the server tests (`python -m unittest -v test_server`) and add tests for scheduling/restarts, races, and malformed requests. The existing tests are not comprehensive.
- Test the Android APK on real devices: offline isolation, Room v6→v7 migration, sign-up and approval, two-user isolation, multi-device conflicts and deletions, activity recreation, logout, and failure handling. Android revision `69f2345` passed CI unit tests and assembled the debug APK, but has not been device-tested.
- Foreground automatic and manual sync only; no background sync, drawing/photo/video preview in the conflict UI, offline-data import, and verified complete photo/video recovery. Library and study metadata sync and automatic session restore remain unverified on real devices. Bot edit requires remove/re-add; provider keys are not used to generate AI summaries. There is no delivery-status screen.
- Operate one API process. Only the Android phone sends reports; multiple enabled phones can duplicate them. Phone outages, Android restrictions or connectivity can delay or prevent delivery. Backups, public exposure and the machine's OS security remain the owner's responsibility.
