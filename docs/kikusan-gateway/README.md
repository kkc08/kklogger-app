# Navidrome-backed Kikusan gateway example

This example lets `/kikusan/` accept either:

1. **Any currently valid Navidrome username/password**, checked dynamically for every request; or
2. An existing Kikusan account in the current Nginx `htpasswd` file, retained as a compatibility path.

The `htpasswd` file is not rewritten or deleted. The Nginx `satisfy any` setting means a successful check by either mechanism authorizes the request. Remove legacy entries only if/when you explicitly want to retire those accounts.

## Files

- `auth_validator.py` — small Python standard-library service used by Nginx `auth_request`. It checks credentials using Navidrome's Subsonic `ping.view` API with a fresh salted token; the user's plaintext password is not sent to Navidrome.
- `Dockerfile` — unprivileged container build for the validator.
- `nginx-kikusan.conf.example` — Nginx location snippet for the existing HTTPS server.
- `test_auth_validator.py` — offline unit tests.

## Integrate with the existing server

1. Copy this directory to the host that runs the reverse proxy, or build it from a checkout available to that host.
2. Add a `kikusan-auth` service to the existing Compose stack using this directory's Dockerfile. Put it on the same private Docker network as the proxy and Navidrome. Set `NAVIDROME_URL` to Navidrome's **private/internal** HTTP or HTTPS base URL, for example `http://navidrome:4533` if that is the actual service name and port in your stack. Do not publish port `8081` to the internet.
3. Merge `nginx-kikusan.conf.example` into the existing HTTPS server block. Replace the backend names/ports and `/etc/nginx/kikusan.htpasswd` with the values already used by the deployment. Keep the existing htpasswd file and entries. The `proxy_set_header Authorization "";` directive is essential: it prevents credentials from reaching Kikusan.
4. Ensure the app's `/kikusan` route points to this Nginx location and that the backend itself is not publicly reachable without the gateway.
5. Validate the Nginx config (`nginx -t`) and reload it. Test one valid Navidrome account, another account, a wrong password, and each legacy htpasswd account. New Navidrome users should work without editing `htpasswd`; deleted/disabled Navidrome users should stop authenticating dynamically.

The proxy-to-Navidrome network should be private and access-controlled. If traffic crosses an untrusted network, configure `NAVIDROME_URL` with HTTPS and a trusted certificate. Keep the public app-to-gateway route HTTPS-only. The validator intentionally logs no request details and fails closed when Navidrome cannot be reached; legacy htpasswd accounts may continue to pass through their independent Nginx check.

## Local tests

Run with Python 3.12 or newer:

```sh
cd docs/kikusan-gateway
python -m unittest -v
```

The tests mock Navidrome and do not need credentials or network access. Never put real Navidrome passwords, cookies, or other secrets in this repository.
