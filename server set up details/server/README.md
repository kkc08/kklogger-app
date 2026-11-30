# Standalone Notepad server package

This folder contains the Python server for the Notepad Android app, the administrator utility, tests, and a Linux systemd unit. It does not require access to Git or the Android project. The matching app uses `https://kk.tail86341f.ts.net/api/notepad/v1`. This is an **initial implementation**, not a verified production deployment: read `instructions for hermes.md` included with the package, perform the checks, and arrange a security review before publishing it with Tailscale Funnel.

Files: `main.py` (account/sync API), `admin.py` (interactive local key/admin operations), `requirements.txt`, `requirements-test.txt`, `test_server.py`, `notepad-server.service`, and the included setup guide. No passwords or keys are included.

Features: registration requiring admin approval; user-scoped records with optimistic versions and tombstones; named OpenRouter/NVIDIA NIM keys; Telegram bot configuration; key metadata for phone-side AI chat; password change and local reset. Telegram messages are a plain text calendar summary: the selected provider key is stored but **not used** for AI generation. Exactly-once Telegram delivery is not guaranteed.

Run one process (`--workers 1`). This version does not send Telegram messages; the opt-in Android sender does. Upgrade or stop any older server with a scheduler to avoid duplicate reports. Notes and calendar are plaintext in the server database, while provider keys and bot tokens are encrypted with the separate key file. See the guide for backups, authentication limits, device behavior, and unimplemented features.

This server does not call AI providers or run web search. The updated Android app uses phone-stored keys to call the selected provider, and optionally contacts a separately installed SearXNG instance in Termux on that same phone. See the included phone setup guide. The work-in-progress version stores encrypted keys/tokens and provides authenticated per-account secret restoration; server or account compromise can expose secrets. It is not yet deployment-ready, and photo/video sync is unimplemented. No real phone/provider/search integration test has been performed.
