#!/usr/bin/env python3
"""Small auth_request service: verify HTTP Basic credentials with Navidrome's Subsonic API."""

from __future__ import annotations

import base64
import hashlib
import json
import os
import secrets
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen


NAVIDROME_URL = os.environ.get("NAVIDROME_URL", "http://navidrome:4533").rstrip("/")
API_VERSION = os.environ.get("SUBSONIC_API_VERSION", "1.16.1")
CLIENT_NAME = "kikusan-auth-gateway"
UPSTREAM_TIMEOUT_SECONDS = float(os.environ.get("UPSTREAM_TIMEOUT_SECONDS", "5"))
MAX_AUTH_HEADER_BYTES = 16_384
MAX_RESPONSE_BYTES = 65_536

parsed_navidrome_url = urlsplit(NAVIDROME_URL)
if parsed_navidrome_url.scheme not in {"http", "https"} or not parsed_navidrome_url.netloc:
    raise RuntimeError("NAVIDROME_URL must be an absolute http:// or https:// URL")
if parsed_navidrome_url.username or parsed_navidrome_url.password or parsed_navidrome_url.query or parsed_navidrome_url.fragment:
    raise RuntimeError("NAVIDROME_URL must not contain credentials, a query, or a fragment")


def verify_with_navidrome(username: str, password: str) -> bool:
    """Use a fresh Subsonic token to check credentials without sending the password upstream."""
    salt = secrets.token_hex(16)
    token = hashlib.md5((password + salt).encode("utf-8"), usedforsecurity=False).hexdigest()
    query = urlencode(
        {
            "u": username,
            "t": token,
            "s": salt,
            "v": API_VERSION,
            "c": CLIENT_NAME,
            "f": "json",
        }
    )
    request = Request(
        f"{NAVIDROME_URL}/rest/ping.view?{query}",
        headers={"Accept": "application/json", "User-Agent": CLIENT_NAME},
        method="GET",
    )
    try:
        with urlopen(request, timeout=UPSTREAM_TIMEOUT_SECONDS) as response:
            if response.status != 200:
                return False
            raw = response.read(MAX_RESPONSE_BYTES + 1)
        if len(raw) > MAX_RESPONSE_BYTES:
            return False
        payload = json.loads(raw)
        return payload.get("subsonic-response", {}).get("status") == "ok"
    except HTTPError as error:
        # Invalid credentials are normally a Subsonic JSON error with HTTP 200;
        # any non-200 response is treated as unauthenticated.
        error.close()
        return False
    except (URLError, TimeoutError, OSError, ValueError, json.JSONDecodeError):
        # Do not disclose upstream details or credentials in the gateway response.
        return False


class AuthHandler(BaseHTTPRequestHandler):
    server_version = "KikusanNavidromeAuth/1.0"

    def log_message(self, _format: str, *_args: object) -> None:
        # Authorization values and upstream URLs must never enter access logs.
        return

    def do_GET(self) -> None:  # noqa: N802 - BaseHTTPRequestHandler API
        if self.path != "/verify":
            self.send_response(404)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return

        header = self.headers.get("Authorization", "")
        if len(header.encode("utf-8", errors="ignore")) > MAX_AUTH_HEADER_BYTES:
            self._unauthorized()
            return
        scheme, separator, encoded = header.partition(" ")
        if not separator or scheme.lower() != "basic":
            self._unauthorized()
            return
        try:
            decoded = base64.b64decode(encoded.strip(), validate=True).decode("utf-8")
        except (ValueError, UnicodeDecodeError):
            self._unauthorized()
            return
        if ":" not in decoded:
            self._unauthorized()
            return
        username, password = decoded.split(":", 1)
        if not username or not password or "\x00" in username or "\x00" in password:
            self._unauthorized()
            return

        try:
            authenticated = verify_with_navidrome(username, password)
        except Exception:
            # Fail closed; never log request credentials or exception details.
            authenticated = False
        if authenticated:
            self.send_response(204)
            self.send_header("Content-Length", "0")
            self.end_headers()
        else:
            self._unauthorized()

    def _unauthorized(self) -> None:
        self.send_response(401)
        self.send_header("WWW-Authenticate", 'Basic realm="Kikusan", charset="UTF-8"')
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_POST(self) -> None:  # noqa: N802 - BaseHTTPRequestHandler API
        self.send_response(405)
        self.send_header("Allow", "GET")
        self.send_header("Content-Length", "0")
        self.end_headers()


def main() -> None:
    server = ThreadingHTTPServer(("0.0.0.0", 8081), AuthHandler)
    server.daemon_threads = True
    server.serve_forever()


if __name__ == "__main__":
    main()
