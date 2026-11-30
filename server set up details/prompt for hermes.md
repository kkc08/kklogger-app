# Prompt for Hermes: review and update the existing Notepad installation

Please re-check the **latest** Notepad repository and update my existing installation as appropriate. You worked on the setup about an hour ago using an earlier package, so first inspect what is actually installed and running; do not assume that previous setup finished or that its files match the current branch.

Repository: https://github.com/kkc08/kklogger-app
Branch: `arena/1b64e13a-kklogger-app`
Current server package: `server set up details/notepad-server-package.zip`
Public URL: `https://kk.tail86341f.ts.net/`

Download the current package from that branch. Read **`instructions for hermes.md`** and **`phone-search-setup.md`** inside it, inspect its server code and tests, and compare it with the service and configuration already installed. If possible, inspect the rest of the updated branch too. If you cannot access the repository, stop and tell me what access is needed. Never ask me to paste passwords, API keys, tokens or other credentials into chat.

Important changes to check:

- The server still handles approved accounts, admin functions and per-user notes/calendar sync. Preserve all existing users, records, sessions, bots, named key entries, database, encryption key and existing working configuration.
- Daily Telegram summaries now run from the **Android phone**, for the previous day at midnight Kerala time. The updated server must not run the old 21:00 Telegram scheduler. Do not claim real delivery without a device/Telegram test.
- AI API calls and web-search orchestration now run from the **Android phone**, not this server. The phone search engine is intended to run separately in Termux on that same phone; **do not install or expose SearXNG on this server for Notepad**. The current server has no `/chat` endpoint and accepts new key name/provider metadata without the AI secret. Existing encrypted server-side AI secrets are retained; do not delete or change keys/bots automatically. Older APKs using server `/chat` will no longer work with the new server.
- If a server-side SearXNG or prior AI service was already installed, determine whether it belongs to Notepad and whether anything else uses it. Propose what to do; do not stop, delete or reconfigure shared services without my explicit approval.

Before changing any files, services, firewall, routes or Funnel settings, tell me what you found and your proposed update, risks, backup and rollback plan; ask for my approval. Back up and verify the existing database and encryption key separately. Do not overwrite the database, regenerate its encryption key, bootstrap another administrator, change/reset passwords, or replace unrelated services. Do not alter Funnel if its existing routing already works, and do not expose new services publicly. Keep the separate restaurant cash application untouched.

After approval, perform only the reviewed updates, restart only the necessary service, run the packaged tests, and verify health, authentication and existing functionality without exposing credentials. Check that the updated server has no `/chat` endpoint and no legacy Telegram scheduler. Inspect logs without printing secret-bearing data. Do not claim phone search, AI responses, sync, or Telegram delivery works end-to-end unless actually tested; the experimental Termux setup and real-device tests are still required.

When finished, tell me precisely what you changed, test results, backup and rollback locations, remaining risks, and what I must do on the Android phone: install the updated APK, re-enter existing AI keys locally, set up SearXNG in Termux according to the phone guide, and configure the single phone sender for Telegram. Include how to change/reset the existing admin password, without asking me to disclose it.
