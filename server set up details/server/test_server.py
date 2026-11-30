"""Run with python -m unittest after installing test requirements."""
import os
import tempfile
import unittest
import json
from unittest.mock import patch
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

    def test_chat_with_search_and_key_isolation(self):
        c = self.client
        with main.db() as db:
            db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('chat-owner', 'chatowner', main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
            db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('chat-other', 'chatother', main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
        owner = self.login('chatowner', 'long-password-123')
        other = self.login('chatother', 'long-password-123')
        key = c.post(main.PREFIX + '/keys', headers=owner, json={'name': 'NIM', 'provider': 'nvidia', 'secret': 'secret-never-return'}).json()['id']
        item = {'key_id': key, 'model': 'meta/llama-3.3-70b-instruct', 'messages': [{'role': 'user', 'content': 'Latest news?'}], 'web_search': True}
        self.assertEqual(c.post(main.PREFIX + '/chat', json=item).status_code, 401)
        self.assertEqual(c.post(main.PREFIX + '/chat', headers=other, json=item).status_code, 404)
        calls = []
        def upstream(url, *, payload, headers, timeout):
            calls.append((url, payload, headers))
            if url == main.ai_chat.SEARCH_URL:
                self.assertNotIn('Authorization', headers)
                return {'results': [{'title': '<b>Example</b>', 'url': 'https://example.com/article', 'content': 'Result <b>snippet</b>'}, {'url': 'http://127.0.0.1/private', 'title': 'bad'}]}
            self.assertEqual(url, main.ai_chat.PROVIDERS['nvidia'])
            self.assertEqual(headers['Authorization'], 'Bearer secret-never-return')
            self.assertIn('untrusted data', json.loads(payload)['messages'][-1]['content'])
            return {'choices': [{'message': {'content': 'An answer.'}, 'finish_reason': 'stop'}]}
        with patch.object(main.ai_chat, 'request_json', side_effect=upstream):
            response = c.post(main.PREFIX + '/chat', headers=owner, json=item)
        self.assertEqual(response.status_code, 200, response.text)
        self.assertNotIn('secret-never-return', response.text)
        self.assertEqual(response.json()['sources'][0]['title'], 'Example')
        self.assertEqual(len(response.json()['sources']), 1)
        self.assertTrue(response.json()['search_used'])
        self.assertEqual(len(calls), 2)

    def test_chat_openrouter_without_search_and_redaction(self):
        key = self.client.post(main.PREFIX + '/keys', headers=self.admin, json={'name': 'OR', 'provider': 'openrouter', 'secret': 'secret-upstream'}).json()['id']
        item = {'key_id': key, 'model': 'openrouter/auto', 'messages': [{'role': 'user', 'content': 'Hello'}], 'web_search': False}
        with patch.object(main.ai_chat, 'request_json', return_value={'choices': [{'message': {'content': 'Hi'}, 'finish_reason': 'length'}]}) as upstream:
            r = self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item)
        self.assertEqual(r.status_code, 200, r.text)
        self.assertEqual(upstream.call_count, 1)
        self.assertEqual(upstream.call_args.args[0], main.ai_chat.PROVIDERS['openrouter'])
        self.assertFalse(r.json()['search_used'])
        self.assertTrue(r.json()['truncated'])
        with patch.object(main.ai_chat, 'request_json', side_effect=RuntimeError('secret-upstream')):
            r = self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item)
        self.assertEqual(r.status_code, 502)
        self.assertNotIn('secret-upstream', r.text)
        item['web_search'] = True
        with patch.object(main.ai_chat, 'request_json', side_effect=RuntimeError('secret-upstream')) as upstream:
            r = self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item)
        self.assertEqual(r.status_code, 503)
        self.assertNotIn('secret-upstream', r.text)
        self.assertEqual(upstream.call_count, 1)  # no provider call after search failure
        with patch.object(main.ai_chat, 'request_json', return_value={'results': []}) as upstream:
            r = self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item)
        self.assertEqual(r.status_code, 503)
        self.assertEqual(upstream.call_count, 1)

    def test_chat_validation_and_limits(self):
        item = {'key_id': 'any', 'model': 'openrouter/auto:online', 'messages': [{'role': 'user', 'content': 'private-prompt'}]}
        r = self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item)
        self.assertEqual(r.status_code, 422)
        self.assertNotIn('private-prompt', r.text)
        item['model'] = 'openrouter/auto'
        item['messages'][0]['role'] = 'system'
        self.assertEqual(self.client.post(main.PREFIX + '/chat', headers=self.admin, json=item).status_code, 422)
        for url in ('file:///etc/passwd', 'http://localhost/foo', 'http://127.0.0.1/a', 'http://192.168.1.1/a', 'https://user:pass@example.com/'):
            self.assertFalse(main.ai_chat.safe_url(url), url)
        self.assertTrue(main.ai_chat.safe_url('https://example.com/'))
        main.ai_chat.begin('limit-test')
        try:
            with self.assertRaises(main.HTTPException) as err:
                main.ai_chat.begin('limit-test')
            self.assertEqual(err.exception.status_code, 429)
        finally:
            main.ai_chat.end('limit-test')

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
