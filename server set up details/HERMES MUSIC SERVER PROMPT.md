# Copy-ready Hermes prompt: Notepad music metadata sync and optional separate music host

Implement the server-side support needed by the Notepad Android music features in this repository. Inspect the current server code and tests first; preserve its existing authentication, admin approval, migrations, and API conventions. Do not assume the account/Notepad server is a media server.

## Non-negotiable data boundary

- The Notepad account server stores and synchronizes **music metadata only**: stable track IDs, title, artist, album, duration, source/provider, source page URL, license identifier/URL, attribution, and user-owned playlist names/order/track references.
- Never upload, proxy, cache, transcode, or download audio bytes, album art, local file paths, Android content URIs, or device-specific playback URLs to/from the Notepad account server. Add explicit request validation and tests that reject these fields or oversized payloads.
- Audio playback and any user-initiated downloads remain on the phone, or on a separate music host chosen and operated by the user. The Notepad service must not perform music discovery or fetch third-party media.
- Do not implement unauthorized Spotify/Deezer catalogue scraping, DRM circumvention, or unrestricted copyrighted-track downloads. Provider/source adapters must use documented, permitted APIs and honor provider terms and open-license attribution requirements.
- Never put OpenRouter/NVIDIA API keys in source, logs, APKs, database records, or Notepad-server configuration. AI calls stay on-device with the user's securely stored provider key unless a separately approved, explicitly secret-managed server feature is requested.

## Work requested

1. Inspect the existing `/capabilities`, `/records`, sync conflict/versioning, account authorization, database migrations, and test fixtures. Keep old clients and existing record formats compatible.
2. Add versioned capability reporting for music metadata and playlist synchronization. Add a metadata-only playlist record type or equivalent authenticated endpoints. Playlists must be scoped to the authenticated user; prevent cross-account reads/writes and validate stable IDs, names, ordering, field lengths, and request sizes. Use optimistic concurrency/version tokens and soft-delete/conflict behavior consistent with existing records.
3. Keep the current music-track metadata capability backward compatible. Explicitly reject binary/media fields and local paths instead of silently accepting or persisting them. Do not alter existing note/study attachment transfer behavior.
4. If designing support for self-hosted streaming, implement only a **separate-host connection descriptor** (user-supplied HTTPS base URL and safe server identity/capabilities), not audio storage or a proxy on the Notepad service. Treat credentials as client-held secrets; do not echo them in responses or logs. Validate URLs against localhost, private/link-local address abuse, user-info, redirects, and unsafe schemes as appropriate to the deployment. Clearly document that the user is responsible for hosting rights-cleared audio.
5. Do not embed or copy code from another project unless its exact license is reviewed, compatible with this repository, and required notices are preserved. Prefer a documented API integration to vendored code.
6. Make the server changes only; do not alter Android UI in this task. Update deployment/migration instructions and automated tests. Never run destructive migrations against production data.

## Required tests

- Approved account can create/list/update/delete its own playlists and sync metadata with version/conflict checks.
- A second account cannot read, alter, or infer the first account's playlists/tracks.
- Unapproved accounts remain denied under the existing registration approval policy.
- Audio payloads, byte arrays/base64 blobs, local URIs/content URIs, and local filesystem paths are rejected and never persisted.
- Existing clients without the new capability continue to sync unaffected records.
- Responses and logs never contain provider API keys or playlist data from another account.
- Migration upgrade and rollback/deployment instructions are verified against test databases; preserve all existing tests.

Before finishing, run the complete server test suite, report files changed and migration/deployment steps, and explicitly state that the Notepad server handles metadata only. Do not deploy, migrate, or modify a production server without the owner's explicit approval.
