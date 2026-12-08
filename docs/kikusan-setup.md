# Connecting Notepad Music to Kikusan

Notepad's Kikusan client connects directly from each Android device to a separately operated Kikusan host. The Notepad account server is not used as a proxy and does not receive Kikusan cookies, audio bytes, or downloaded tracks.

## Security requirements

Kikusan's upstream API has no built-in authentication. Do not expose its port directly to the public internet. Put it behind an HTTPS reverse proxy with Basic Authentication and restrict network access (for example, to an approved private tailnet). The proxy must remove the `Authorization` header before forwarding requests to Kikusan. Do not enable any remote route until the HTTPS gateway is configured and the Android client has been built and tested.

The Android client now sends Basic Auth on Kikusan API calls, cookie upload, queue requests/status, and preview playback. The username and password are saved in AndroidX `EncryptedSharedPreferences`; the password field is write-only in the UI (blank keeps the saved password for the same host). Use a unique proxy username/password per device so a single device can be revoked independently. Never reuse the Kikusan proxy password for another service.

## Share one HTTPS domain with Navidrome

Kikusan and Navidrome remain separate services; the app cannot combine their servers or credentials. You can avoid publishing two hostnames by routing them through one HTTPS reverse-proxy domain using distinct paths, for example:

- Navidrome: `https://music.example.net/`
- Kikusan: `https://music.example.net/kikusan/`

Configure the proxy so `/kikusan/` is stripped before forwarding to Kikusan's root API, while `/` (or your chosen Navidrome path) goes to Navidrome. Keep Kikusan's Basic Auth gateway on its path and strip its `Authorization` header before proxying upstream; do not reuse Navidrome credentials. The app's Kikusan settings can suggest `https://<Navidrome-host>/kikusan` after Navidrome has been saved. This requires a proxy route on the host; changing the app URL alone cannot create that route.

## App behavior

1. In Notepad, open **Settings → Kikusan music host**.
2. Enter the HTTPS URL, reverse-proxy username, and password. Confirm that you control and trust the gateway, then save. The app requires HTTPS and does not accept credentials embedded in the URL.
3. In that settings section choose **Upload cookies.txt** and select a Netscape-format cookie export. Notepad checks the extension, text format, and 1 MiB maximum, then uploads it directly to Kikusan over HTTPS. Notepad does not persist the cookie contents.
4. Use **Check cookie status** or **Delete uploaded cookies** to manage the host-side cookie file. An environment-configured cookie file on Kikusan is separate and is not removed by the delete endpoint.
5. In **Music → Internet songs → Kikusan · YouTube Music**, search and stream through Kikusan's full-audio preview endpoint. The preview request carries the reverse-proxy credentials; it is not a short preview clip.
6. Downloads are submitted through Kikusan's single-worker queue (`POST /api/queue/add`) and the app polls `GET /api/queue/jobs` for completion. The app does not call the direct, unqueued `/api/download` endpoint. The queue is serialized by the Kikusan service, including requests from other clients that also use its queue API.

Cookie exports are Google account session credentials. Treat them like passwords: export them only on a trusted device, do not share or commit them, restrict who can reach Kikusan, and revoke the relevant Google session if a cookie may have been exposed. Kikusan uses third-party `ytmusicapi`/`yt-dlp` behavior that can change and may be subject to YouTube terms and copyright restrictions. Use only for activity you are authorized to perform and comply with applicable terms and law.

## Scope not yet implemented

- The app does not yet browse a Navidrome library or stream downloaded tracks through a Navidrome/Subsonic API.
- The Android integration has not yet been built and tested in this workspace. Do not expose a Kikusan gateway until a successful build and device-level authentication/playback/queue verification.
- The Hermes deployment plan (including Tailscale Serve, Nginx, directories, permissions, container deployment, and Navidrome changes) remains a proposal. No server deployment or configuration is approved by this document.

## Upstream project and licensing

This integration uses Kikusan's documented HTTP endpoints; it does not bundle or copy Kikusan source code or dependencies. Kikusan is published under the MIT License: <https://github.com/dadav/kikusan/blob/main/LICENSE>. Reassess its API, security model, and license before vendoring any upstream code in a future release.
