# Connecting Notepad Music to Kikusan

Notepad's Kikusan client connects directly from each Android device to a separately operated Kikusan host. The Notepad account server is not used as a proxy and does not receive Kikusan cookies, audio bytes, or downloaded tracks.

## Shared Navidrome/Kikusan login

The Android app uses one saved Navidrome login for both services. Its Navidrome base URL is built into this APK as `https://kk.tail86341f.ts.net:8443`; Kikusan is reached at `https://kk.tail86341f.ts.net:8443/kikusan`. The reverse proxy routes `/` to Navidrome and strips `/kikusan/` before forwarding to Kikusan's authenticated Nginx gateway.

For this to work, the Kikusan Basic Auth gateway must accept the same username and password as the Navidrome account. The app sends the Navidrome credentials to the HTTPS gateway on Kikusan requests. Nginx must validate them and strip the `Authorization` header before forwarding to Kikusan; Kikusan itself should never receive the credentials. If the gateway credentials do not match, Kikusan calls will return 401/403 even when Navidrome login succeeds.

Sharing a password across services increases the impact if either credential store is compromised. Prefer a dedicated Navidrome account with only the access needed for the app, and use that account for both logins. Keep the Kikusan backend private and its public route protected by HTTPS Basic Auth. Do not expose Kikusan's unauthenticated port directly to the internet.

## App setup

1. Log in once to Navidrome in the app using the built-in server address. The username and password are stored encrypted on the device. After a successful login, the login dialog closes; use **Log out** to clear the saved credentials.
2. Open **Settings → Kikusan music host**. Choose **Use Navidrome address (/kikusan)**, confirm that you control and trust this HTTPS gateway, then save the Kikusan address. No second Kikusan username/password entry is needed.
3. The app uses the saved Navidrome login for Kikusan API requests, preview streaming, cookie upload, and queue operations. In Kikusan settings you can choose **Upload cookies.txt** to send a Netscape-format cookie export directly to Kikusan over HTTPS. Cookie data is read into memory only for upload and is not persisted by Notepad.
4. Use **Check cookie status** or **Delete uploaded cookies** to manage the host-side cookie file. An environment-configured cookie file on Kikusan is separate and is not removed by the delete endpoint.
5. In **Music → Internet songs → Kikusan · YouTube Music**, search and stream through Kikusan's audio preview endpoint. Downloads are submitted through Kikusan's single-worker queue (`POST /api/queue/add`) and the app polls `GET /api/queue/jobs` for completion. The app does not call the direct, unqueued `/api/download` endpoint.

Cookie exports are Google account session credentials. Treat them like passwords: export them only on a trusted device, do not share or commit them, restrict who can reach Kikusan, and revoke the relevant Google session if a cookie may have been exposed. Kikusan uses third-party `ytmusicapi`/`yt-dlp` behavior that can change and may be subject to YouTube terms and copyright restrictions. Use only for activity you are authorized to perform and comply with applicable terms and law.

## Upstream project and licensing

This integration uses Kikusan's documented HTTP endpoints; it does not bundle or copy Kikusan source code or dependencies. Kikusan is published under the MIT License: <https://github.com/dadav/kikusan/blob/main/LICENSE>. Reassess its API, security model, and license before vendoring any upstream code in a future release.
