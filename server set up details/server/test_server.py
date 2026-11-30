"""Run with python -m unittest after installing test requirements."""
import os
import tempfile
import unittest
from pathlib import Path
from cryptography.fernet import Fernet

_tmp = tempfile.TemporaryDirectory()
os.environ['NOTEPAD_DB'] = str(Path(_tmp.name) / 'db.sqlite')
os.environ['NOTEPAD_KEY_FILE'] = str(Path(_tmp.name) / 'key')
Path(os.environ['NOTEPAD_KEY_FILE']).write_bytes(Fernet.generate_key())
import main
from fastapi.testclient import TestClient


class ServerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.client = TestClient(main.app)
        cls.client.__enter__()
        with main.db() as c:
            c.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('admin-id', 'admin', main.PASSWORDS.hash('a-strong-password'), 'admin', 'approved'))
        cls.admin = cls.login('admin', 'a-strong-password')

    @classmethod
    def tearDownClass(cls):
        cls.client.__exit__(None, None, None)
        _tmp.cleanup()

    @classmethod
    def login(cls, username, password):
        result = cls.client.post(main.PREFIX + '/auth/login', json={'username': username, 'password': password})
        assert result.status_code == 200, result.text
        return {'Authorization': 'Bearer ' + result.json()['token']}

    def test_account_isolation_approval_and_conflicts(self):
        c = self.client
        for name in ('alice', 'bobby'):
            self.assertEqual(c.post(main.PREFIX + '/auth/register', json={'username': name, 'password': 'long-password-123'}).status_code, 202)
            self.assertEqual(c.post(main.PREFIX + '/auth/login', json={'username': name, 'password': 'long-password-123'}).status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/admin/pending').status_code, 401)
        pending = c.get(main.PREFIX + '/admin/pending', headers=self.admin).json()['users']
        for u in pending:
            self.assertEqual(c.post(main.PREFIX + '/admin/users/' + u['id'] + '/approve', headers=self.admin).status_code, 200)
        a = self.login('alice', 'long-password-123')
        b = self.login('bobby', 'long-password-123')
        self.assertEqual(c.get(main.PREFIX + '/admin/pending', headers=a).status_code, 403)
        record = {'kind': 'note', 'id': 'note-1', 'base_version': 0, 'data': {'title': 'private', 'body': '', 'tags': '', 'updated': 1, 'drawingData': None}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=record, headers=a).json()['version'], 1)
        self.assertEqual(c.get(main.PREFIX + '/records', headers=b).json()['records'], [])
        self.assertEqual(c.put(main.PREFIX + '/records', json=record, headers=a).status_code, 409)
        key = c.post(main.PREFIX + '/keys', headers=a, json={'name': 'my key', 'provider': 'nvidia', 'secret': 'very-secret'}).json()['id']
        self.assertNotIn('very-secret', c.get(main.PREFIX + '/keys', headers=a).text)
        bot = {'name': 'my bot', 'token': '123456:abcdefghijklmnopqrstuvwxyz', 'key_id': key, 'chats': ['12345', '-12345']}
        self.assertEqual(c.post(main.PREFIX + '/bots', headers=b, json=bot).status_code, 400)
        self.assertEqual(c.post(main.PREFIX + '/bots', headers=a, json=bot).status_code, 200)
        self.assertEqual(c.delete(main.PREFIX + '/keys/' + key, headers=a).status_code, 409)
        with main.db() as db:
            self.assertNotIn(b'very-secret', bytes(db.execute('SELECT secret FROM api_keys WHERE id=?', (key,)).fetchone()[0]))

    def test_new_keys_do_not_require_server_secrets_and_no_server_chat(self):
        r = self.client.post(main.PREFIX + '/keys', headers=self.admin, json={'name': 'phone key', 'provider': 'nvidia'})
        self.assertEqual(r.status_code, 200, r.text)
        with main.db() as db:
            encrypted = db.execute('SELECT secret FROM api_keys WHERE id=?', (r.json()['id'],)).fetchone()['secret']
        self.assertEqual(main.cipher().decrypt(encrypted), b'')
        self.assertEqual(self.client.post(main.PREFIX + '/chat', headers=self.admin, json={}).status_code, 404)

    def test_server_does_not_start_legacy_telegram_scheduler(self):
        # The phone is now the only sender; service startup must not create a sender.
        self.assertFalse(hasattr(main, 'scheduler'))
        self.assertFalse(hasattr(main, 'send_daily'))

    def test_invalid_input_does_not_echo_secrets(self):
        r = self.client.post(main.PREFIX + '/auth/register', json={'username': '!', 'password': 'do-not-echo-secret'})
        self.assertEqual(r.status_code, 422)
        self.assertNotIn('do-not-echo-secret', r.text)
        self.assertEqual(self.client.post(main.PREFIX + '/auth/register', content=b'x' * (main.MAX_BODY + 1), headers={'Content-Type': 'application/json'}).status_code, 413)
        self.assertEqual(self.client.post(main.PREFIX + '/auth/login', json={'username': 'missing-user', 'password': 'wrong'}).status_code, 401)

    def test_password_change_revokes_sessions(self):
        h = self.login('admin', 'a-strong-password')
        r = self.client.post(main.PREFIX + '/auth/change-password', headers=h, json={'current_password': 'a-strong-password', 'new_password': 'another-strong-password'})
        self.assertEqual(r.status_code, 200)
        self.assertEqual(self.client.get(main.PREFIX + '/admin/pending', headers=h).status_code, 401)

if __name__ == '__main__':
    unittest.main()
