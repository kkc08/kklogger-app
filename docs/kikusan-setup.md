# Connecting Notepad Music to Kikusan

Notepad's Kikusan client connects directly from each Android device to a separately operated Kikusan host. The Notepad account server is not used as a proxy and does not receive Kikusan cookies, audio bytes, or downloaded tracks.

## Shared Navidrome/Kikusan login

The Android app uses one saved Navidrome login for both services. Its Navidrome base URL is built into this APK as `https://kk.tail86341f.ts.net:8443/navidrome`; Kikusan is reached at `https://kk.tail86341f.ts.net:8443/kikusan`. Tailscale Funnel terminates TLS on port 8443 and forwards to Caddy; Caddy routes `/navidrome/*` to Navidrome and strips `/kikusan/` before forwarding to Kikusan's authenticated Nginx gateway.

For this to work, the Kikusan HTTPS gateway must accept the same username and password as **any valid Navidrome account**, including accounts created later. The app sends the currently saved Navidrome credentials on Kikusan requests; it does not select or provision a particular server-side user. A fixed `htpasswd` file alone is not sufficient because every account/password change would need manual synchronization. The live server has been reported as configured with dynamic Navidrome validation plus the existing `htpasswd` accounts as a compatibility path. The example integration in [`docs/kikusan-gateway/`](kikusan-gateway/README.md) documents the expected security pattern: strip `Authorization` before forwarding to Kikusan, which must never receive the credentials.

Sharing a password across services increases the impact if either credential store is compromised. Prefer a dedicated Navidrome account with only the access needed for the app, and use that account for both logins. Keep the Kikusan backend private and its public route protected by HTTPS Basic Auth. Do not expose Kikusan's unauthenticated port directly to the internet.

## App setup

1. Log in once to Navidrome in the app. The server address is built into the app; the login window asks only for your username and password. Credentials are stored encrypted on the device.
2. After successful login, the connection card disappears and a small **Log out** control appears at the top-right of the music screen. Kikusan automatically uses the saved Navidrome login at the built-in `/kikusan` path; there is no separate Kikusan URL or password to enter.
3. In **Music → Internet songs → Kikusan · YouTube Music**, search and stream through Kikusan's audio preview endpoint. Downloads are submitted through Kikusan's single-worker queue (`POST /api/queue/add`) and the app polls `GET /api/queue/jobs` for completion. The app does not call the direct, unqueued `/api/download` endpoint.

The app does not provide a cookie upload control. If Kikusan needs a YouTube cookie file, configure it on the Kikusan host using the server's secure procedure; do not send cookie files or account credentials in chat. Kikusan uses third-party `ytmusicapi`/`yt-dlp` behavior that can change and may be subject to YouTube terms and copyright restrictions. Use only for activity you are authorized to perform and comply with applicable terms and law.

## Upstream project and licensing

This integration uses Kikusan's documented HTTP endpoints; it does not bundle or copy Kikusan source code or dependencies. Kikusan is published under the MIT License: <https://github.com/dadav/kikusan/blob/main/LICENSE>. Reassess its API, security model, and license before vendoring any upstream code in a future release.
