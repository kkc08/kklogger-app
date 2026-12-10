import hashlib
import json
import unittest
from unittest.mock import patch
from urllib.parse import parse_qs, urlsplit

import auth_validator


class FakeResponse:
    status = 200

    def __init__(self, payload):
        self.payload = payload

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return None

    def read(self, _limit):
        return json.dumps(self.payload).encode("utf-8")


class AuthValidatorTests(unittest.TestCase):
    @patch("auth_validator.urlopen")
    def test_validates_credentials_with_subsonic_token_not_plaintext_password(self, mocked_urlopen):
        mocked_urlopen.return_value = FakeResponse({"subsonic-response": {"status": "ok"}})
        self.assertTrue(auth_validator.verify_with_navidrome("guest", "secret"))

        request = mocked_urlopen.call_args.args[0]
        query = parse_qs(urlsplit(request.full_url).query)
        self.assertEqual(query["u"], ["guest"])
        self.assertEqual(query["c"], [auth_validator.CLIENT_NAME])
        self.assertEqual(query["f"], ["json"])
        self.assertNotIn("secret", request.full_url)
        self.assertEqual(
            query["t"][0],
            hashlib.md5(("secret" + query["s"][0]).encode("utf-8"), usedforsecurity=False).hexdigest(),
        )

    @patch("auth_validator.urlopen")
    def test_rejects_failed_subsonic_authentication(self, mocked_urlopen):
        mocked_urlopen.return_value = FakeResponse({"subsonic-response": {"status": "failed"}})
        self.assertFalse(auth_validator.verify_with_navidrome("guest", "wrong"))

    @patch("auth_validator.urlopen", side_effect=TimeoutError("upstream unavailable"))
    def test_fails_closed_when_navidrome_is_unavailable(self, _mocked_urlopen):
        self.assertFalse(auth_validator.verify_with_navidrome("guest", "secret"))


if __name__ == "__main__":
    unittest.main()
