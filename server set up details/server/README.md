# Standalone Notepad server package

This folder contains the Python server for the Notepad Android app, the administrator utility, tests, and a Linux systemd unit. It does not require access to Git or the Android project. The matching app uses `https://kk.tail86341f.ts.net/api/notepad/v1`. This is an **initial implementation**, not a verified production deployment: read `instructions for hermes.md` included with the package, perform the checks, and arrange a security review before publishing it with Tailscale Funnel.

Files: `main.py` (API), `ai_chat.py` (bounded provider calls and private SearXNG search), `admin.py` (interactive local key/admin operations), `requirements.txt`, `requirements-test.txt`, `test_server.py`, `notepad-server.service`, and the included setup guide. No passwords or keys are included.

Features: registration requiring admin approval; user-scoped records with optimistic versions and tombstones; named OpenRouter/NVIDIA NIM keys; Telegram bot configuration; authenticated AI chat with optional private SearXNG search; password change and local reset. Telegram messages are a plain text calendar summary: the selected provider key is stored but **not used** for AI generation. Exactly-once Telegram delivery is not guaranteed.

Run one process (`--workers 1`). This version does not send Telegram messages; the opt-in Android sender does. Upgrade or stop any older server with a scheduler to avoid duplicate reports. Notes and calendar are plaintext in the server database, while provider keys and bot tokens are encrypted with the separate key file. See the guide for backups, authentication limits, device behavior, and unimplemented features.

AI chat needs an updated server and an account-owned OpenRouter or NVIDIA key. Web search additionally requires a locally installed SearXNG JSON API at 127.0.0.1:8888 (see guide); never expose that service to the public. The last user question is sent to outside search engines; the chat and snippets go to the selected AI provider. Provider charges may apply. No real provider/search integration test has been performed.
