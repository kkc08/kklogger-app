# Legacy experimental phone-local SearXNG setup

> **Obsolete:** Current AI Chat does not use this Termux/SearXNG setup or a localhost endpoint. Web search now queries public DuckDuckGo/Bing endpoints directly from the phone. Keep this file only as historical setup documentation; do not install it to enable the current feature.

This guide describes a previous experimental SearXNG JSON endpoint **on the same Android phone** at `http://127.0.0.1:8888/search`. It does not describe the current AI Chat search implementation. SearXNG is a metasearch engine, not an offline copy of the web: it sends queries to outside search engines, which can see the query and phone IP, block or rate-limit it. The phone also sends chat context and result snippets directly to the selected AI provider; provider/model charges can apply.

**This installation procedure has not been tested on an Android device.** SearXNG and its native Python dependencies can be difficult to compile in Termux, consume substantial storage/CPU, and may be incompatible with some Android/Termux versions (especially `curl_cffi`, `lxml`, or `msgspec`). SearXNG versions and package repositories change. This is a manual, advanced setup, not something bundled in the APK. Do not claim it works until an actual phone test succeeds. The app itself and Termux can be paused or killed by Android; start SearXNG again before searching. Force-stop, reboot, battery restrictions and lack of connectivity can prevent it running.

## 1. Prepare Termux on the phone

1. Install a current Termux distribution from its official [F-Droid](https://f-droid.org/packages/com.termux/) or [GitHub releases](https://github.com/termux/termux-app/releases). Review its source and permissions. Do not mix Termux app/plugin builds from different signing sources. No root is required. The app is separate from Notepad.
2. Ensure adequate free storage, a working network, and a recent supported Termux installation. Read each command before running it. The package upgrade changes packages inside Termux; do not do it if that would disrupt an existing environment. Back it up first if needed.
3. In Termux (not on the server), inspect whether `~/notepad-searxng` already exists and whether local port 8888 is already in use. Stop and resolve conflicts rather than overwriting existing data or services.

```sh
pkg update && pkg upgrade
pkg install git python curl clang make pkg-config libxml2 libxslt libffi openssl rust
# Stop if this directory already exists.
test ! -e "$HOME/notepad-searxng" || { echo 'Directory already exists; stop'; exit 1; }
git clone https://github.com/searxng/searxng.git "$HOME/notepad-searxng"
cd "$HOME/notepad-searxng"
# A specific snapshot for review/reproducibility; review security updates before use.
git checkout --detach ac80ddb032691c723bdf0ecb4ab71848036a6cb7
python -m venv .venv
. .venv/bin/activate
python -m pip install --upgrade pip setuptools wheel pyyaml
python -m pip install -r requirements.txt
python -m pip install --no-build-isolation --no-deps -e .
```

If a command fails, stop and record the **non-secret** error; do not continue or bypass errors. Native builds can take a long time and are not guaranteed to succeed. Do not install random fixes from untrusted sources. The pinned snapshot must be reviewed and updated deliberately when security fixes are available.

## 2. Configure local-only JSON search

Create a private, randomly generated SearXNG secret; do not share it. The following refuses to replace an existing config:

```sh
cd "$HOME/notepad-searxng"
python - <<'PY'
import os, secrets
from pathlib import Path
p = Path.home() / 'notepad-searxng-settings.yml'
if p.exists():
    raise SystemExit('Config exists; refusing to replace it')
fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
with os.fdopen(fd, 'w') as f:
    f.write('use_default_settings: true\nserver:\n  secret_key: "' + secrets.token_hex(32) + '"\n  bind_address: "127.0.0.1"\n  port: 8888\n  limiter: false\n  public_instance: false\nsearch:\n  formats:\n    - html\n    - json\n')
PY
export SEARXNG_SETTINGS_PATH="$HOME/notepad-searxng-settings.yml"
python -m searx.webapp
```

Keep the Termux session running. The development server above is intended only for this private, single-device experiment, **not production or public use**. Never bind to `0.0.0.0`, share this local endpoint, or expose it through Tailscale Funnel. Android app sandboxes share loopback: another app on the phone may access or impersonate this unauthenticated local service. Do not use search for sensitive queries on a device with untrusted apps; search snippets are also untrusted prompt-injection material.

Open a second Termux session and test without copying API keys:

```sh
curl --fail --silent -X POST http://127.0.0.1:8888/search \
  --data-urlencode 'q=example' --data 'format=json' --data 'categories=general'
```

The response should be JSON with nonempty `results`; a 403 means JSON may not be enabled, and empty results may mean engines are blocked or unavailable. Do not publish personal queries or secrets while troubleshooting. On later starts, open Termux and run:

```sh
cd "$HOME/notepad-searxng"
. .venv/bin/activate
export SEARXNG_SETTINGS_PATH="$HOME/notepad-searxng-settings.yml"
python -m searx.webapp
```

## 3. In Notepad

Install the updated APK and sign in online. In this work-in-progress version, saved AI keys and bot tokens are intended to restore automatically from the encrypted account store to the phone; AI and Telegram calls still originate from the phone. A server or account compromise can expose stored secrets. Empty legacy key entries cannot be restored and need re-entry. Keep reports enabled on only one phone. The code has not been tested on a real device; photos and videos do not sync yet. Do not treat this revision as the final upgrade.

Leave Search web on and ask a question. Confirm actual results and linked sources; then test again with search off. The listed links are results supplied to the model, not verified citations. Check search and provider costs, avoid sensitive prompts, and verify factual answers. If search fails, inspect Termux locally and the JSON test above; do not silently switch to a public search instance. Offline mode does not run AI chat. A provider request already in flight may complete after leaving online mode.
