"""Run with python -m unittest after installing test requirements."""
import os
import tempfile
import unittest
import hashlib
import shutil
import subprocess
import sys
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
        # Unit tests must not depend on how much free space the test machine has.
        cls.storage_floor = patch.object(main, 'MEDIA_MIN_FREE', 0)
        cls.storage_floor.start()
        cls.client = TestClient(main.app)
        cls.client.__enter__()
        with main.db() as c:
            c.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('admin-id', 'admin', main.PASSWORDS.hash('a-strong-password'), 'admin', 'approved'))
        cls.admin = cls.login('admin', 'a-strong-password')

    @classmethod
    def tearDownClass(cls):
        cls.client.__exit__(None, None, None)
        cls.storage_floor.stop()
        _tmp.cleanup()

    @classmethod
    def login(cls, username, password):
        result = cls.client.post(main.PREFIX + '/auth/login', json={'username': username, 'password': password})
        assert result.status_code == 200, result.text
        return {'Authorization': 'Bearer ' + result.json()['token']}

    def test_account_isolation_approval_and_conflicts(self):
        c = self.client
        for name in ('alice', 'bobby'):
            response = c.post(main.PREFIX + '/auth/register', json={'username': name, 'password': 'long-password-123'})
            self.assertEqual(response.status_code, 202)
            self.assertIn('administrator approval', response.json()['message'])
            self.assertEqual(c.post(main.PREFIX + '/auth/login', json={'username': name, 'password': 'long-password-123'}).status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/admin/pending').status_code, 401)
        pending = c.get(main.PREFIX + '/admin/pending', headers=self.admin).json()['users']
        self.assertEqual({u['username'] for u in pending}, {'alice', 'bobby'})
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

    def test_public_and_private_chat_visibility_requires_approved_accounts(self):
        c = self.client
        accounts = [('chat-a', 'chata', 'approved'), ('chat-b', 'chatb', 'approved'), ('chat-c', 'chatc', 'approved'), ('chat-pending', 'chatpending', 'pending')]
        with main.db() as db:
            for user_id, username, status in accounts:
                db.execute('INSERT INTO users VALUES (?,?,?,?,?)', (user_id, username, main.PASSWORDS.hash('long-password-123'), 'user', status))
        alice = self.login('chata', 'long-password-123')
        bob = self.login('chatb', 'long-password-123')
        outsider = self.login('chatc', 'long-password-123')
        self.assertEqual(c.get(main.PREFIX + '/chat/users').status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/chat/messages', headers=alice).status_code, 200)
        listed = c.get(main.PREFIX + '/chat/users', headers=alice).json()['users']
        self.assertIn({'id': 'chat-b', 'username': 'chatb'}, listed)
        self.assertNotIn({'id': 'chat-pending', 'username': 'chatpending'}, listed)

        public = {'body': 'hello everyone'}
        self.assertEqual(c.post(main.PREFIX + '/chat/messages', headers=alice, json=public).status_code, 201)
        self.assertEqual(c.get(main.PREFIX + '/chat/messages', headers=bob).json()['messages'][0]['body'], 'hello everyone')

        private = {'body': 'only for Bob', 'recipient_id': 'chat-b'}
        self.assertEqual(c.post(main.PREFIX + '/chat/messages', headers=alice, json=private).status_code, 201)
        conversation = c.get(main.PREFIX + '/chat/messages?peer_id=chat-a', headers=bob).json()['messages']
        self.assertEqual(conversation[-1]['body'], 'only for Bob')
        self.assertEqual(c.get(main.PREFIX + '/chat/messages?peer_id=chat-b', headers=alice).json()['messages'][-1]['body'], 'only for Bob')
        not_participant = c.get(main.PREFIX + '/chat/messages?peer_id=chat-a', headers=outsider)
        self.assertEqual(not_participant.status_code, 200, not_participant.text)
        self.assertEqual(not_participant.json()['messages'], [])
        self.assertEqual(c.get(main.PREFIX + '/chat/messages?peer_id=chat-pending', headers=alice).status_code, 404)
        self.assertEqual(c.post(main.PREFIX + '/chat/messages', headers=alice, json={'body': 'bad target', 'recipient_id': 'chat-pending'}).status_code, 404)
        self.assertEqual(c.post(main.PREFIX + '/chat/messages', headers=alice, json={'body': '   '}).status_code, 422)
        self.assertEqual(c.post(main.PREFIX + '/chat/messages', headers=alice, json={'body': 'self', 'recipient_id': 'chat-a'}).status_code, 422)
        self.assertEqual(c.get(main.PREFIX + '/chat/messages?peer_id=chat-b', headers=alice).status_code, 200)

    def test_secret_restore_is_user_scoped_and_revoked_on_logout(self):
        c = self.client
        with main.db() as db:
            for uid, name in (('restore-1', 'restoreone'), ('restore-2', 'restoretwo')):
                db.execute('INSERT INTO users VALUES (?,?,?,?,?)', (uid, name, main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
        a = self.login('restoreone', 'long-password-123')
        b = self.login('restoretwo', 'long-password-123')
        self.assertEqual(c.get(main.PREFIX + '/restore/secrets').status_code, 401)
        self.assertEqual(c.post(main.PREFIX + '/keys', headers=a, json={'name': 'missing', 'provider': 'nvidia'}).status_code, 422)
        key = c.post(main.PREFIX + '/keys', headers=a, json={'name': 'private', 'provider': 'nvidia', 'secret': 'private-api-key'}).json()['id']
        bot = c.post(main.PREFIX + '/bots', headers=a, json={'name': 'bot', 'token': '123456:abcdefghijklmnopqrstuvwxyz', 'key_id': key, 'chats': ['12345']}).json()['id']
        session_response = c.get(main.PREFIX + '/auth/session', headers=a)
        self.assertEqual(session_response.status_code, 200)
        self.assertEqual(session_response.json(), {'id': 'restore-1', 'username': 'restoreone', 'is_admin': False})
        self.assertNotIn(a['Authorization'][7:], session_response.text)
        self.assertEqual(c.get(main.PREFIX + '/auth/session').status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/auth/session', headers=b).json()['id'], 'restore-2')
        with main.db() as db:
            db.execute('UPDATE sessions SET expires=0 WHERE token_hash=?', (hashlib.sha256(b['Authorization'][7:].encode()).hexdigest(),))
        self.assertEqual(c.get(main.PREFIX + '/auth/session', headers=b).status_code, 401)
        b = self.login('restoretwo', 'long-password-123')
        response = c.get(main.PREFIX + '/restore/secrets', headers=a)
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.headers['cache-control'], 'no-store')
        self.assertEqual(response.json()['keys'], [{'id': key, 'secret': 'private-api-key'}])
        self.assertEqual(response.json()['bots'][0]['id'], bot)
        self.assertEqual(response.json()['bots'][0]['token'], '123456:abcdefghijklmnopqrstuvwxyz')
        self.assertEqual(c.get(main.PREFIX + '/restore/secrets', headers=b).json(), {'keys': [], 'bots': []})
        self.assertNotIn('private-api-key', c.get(main.PREFIX + '/keys', headers=a).text)
        self.assertNotIn('123456:abcdefghijklmnopqrstuvwxyz', c.get(main.PREFIX + '/bots', headers=a).text)
        c.post(main.PREFIX + '/auth/logout', headers=a)
        self.assertEqual(c.get(main.PREFIX + '/restore/secrets', headers=a).status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/auth/session', headers=a).status_code, 401)
        self.assertEqual(c.post(main.PREFIX + '/chat', headers=self.admin, json={}).status_code, 404)

    def test_library_and_study_records_are_scoped_and_validate(self):
        c = self.client
        a = self.admin
        for kind, record_id, data in (
            ('library', 'book-1', {'name': 'A book', 'type': 'BOOK', 'parentId': None}),
            ('study', 'session-1', {'title': 'Focus', 'startedAt': 100, 'endedAt': 200, 'breakSeconds': 10}),
        ):
            item = {'kind': kind, 'id': record_id, 'base_version': 0, 'data': data}
            self.assertEqual(c.put(main.PREFIX + '/records', headers=a, json=item).status_code, 200)
            self.assertEqual(c.put(main.PREFIX + '/records', headers=a, json=item).status_code, 409)
        invalid = {'kind': 'study', 'id': 'bad', 'base_version': 0, 'data': {'title': 'x', 'startedAt': True, 'endedAt': 1, 'breakSeconds': 0}}
        self.assertEqual(c.put(main.PREFIX + '/records', headers=a, json=invalid).status_code, 422)
        self.assertEqual(c.put(main.PREFIX + '/records', headers=a, json={'kind': 'library', 'id': 'bad', 'base_version': 0, 'data': {'name': 'x', 'type': 'BAD'}}).status_code, 422)

    def test_music_metadata_records_are_scoped_and_validated(self):
        c, owner = self.client, self.admin
        track = {
            'kind': 'music',
            'id': 'a' * 64,
            'base_version': 0,
            'data': {'title': 'Song', 'artist': 'Artist', 'album': 'Album', 'durationMs': 180000, 'source': 'wikimedia', 'sourceUrl': 'https://commons.wikimedia.org/wiki/File:Song.ogg', 'license': 'CC BY-SA 4.0', 'licenseUrl': 'https://creativecommons.org/licenses/by-sa/4.0/', 'attribution': 'Artist'},
        }
        self.assertEqual(c.get(main.PREFIX + '/capabilities', headers=owner).json()['music_library'], 1)
        self.assertEqual(c.put(main.PREFIX + '/records', json=track, headers=owner).status_code, 200)
        remote = c.get(main.PREFIX + '/records', headers=owner).json()['records']
        saved = next(record for record in remote if record['kind'] == 'music')
        self.assertEqual(saved['data'], track['data'])
        with main.db() as db:
            db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('music-other', 'musicother', main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
        other = self.login('musicother', 'long-password-123')
        self.assertEqual(c.get(main.PREFIX + '/records', headers=other).json()['records'], [])
        invalid = [
            {**track, 'id': 'bad-duration', 'data': {**track['data'], 'durationMs': True}},
            {**track, 'id': 'long-duration', 'data': {**track['data'], 'durationMs': 86_400_001}},
            {**track, 'id': 'bad-title', 'data': {**track['data'], 'title': 12}},
            {**track, 'id': 'long-artist', 'data': {**track['data'], 'artist': 'x' * 301}},
            {**track, 'id': 'bad-source', 'data': {**track['data'], 'source': 'unknown'}},
            {**track, 'id': 'http-source', 'data': {**track['data'], 'sourceUrl': 'http://example.org/audio.mp3'}},
        ]
        for item in invalid:
            self.assertEqual(c.put(main.PREFIX + '/records', json=item, headers=owner).status_code, 422)

    def test_note_hierarchy_is_scoped_and_protected_from_old_clients(self):
        c, owner = self.client, self.admin
        with main.db() as db:
            db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('hierarchy-other', 'hierarchyother', main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
        other = self.login('hierarchyother', 'long-password-123')
        self.assertEqual(c.get(main.PREFIX + '/capabilities').status_code, 401)
        self.assertEqual(c.get(main.PREFIX + '/capabilities', headers=owner).json()['note_hierarchy'], 1)
        book = {'kind': 'library', 'id': 'book-h', 'base_version': 0, 'data': {'name': 'Book', 'type': 'BOOK', 'parentId': None}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=book, headers=owner).status_code, 200)
        data = {'title': 'Organized', 'body': 'private', 'tags': '', 'updated': 1, 'drawingData': None, 'libraryId': 'book-h'}
        note = {'kind': 'note', 'id': 'hierarchy-note', 'base_version': 0, 'hierarchy_supported': True, 'data': data}
        self.assertEqual(c.put(main.PREFIX + '/records', json=note, headers=owner).status_code, 200)
        self.assertEqual(c.get(main.PREFIX + '/records', headers=other).json()['records'], [])
        stored = c.get(main.PREFIX + '/records', headers=owner).json()['records']
        self.assertEqual(next(r for r in stored if r['id'] == 'hierarchy-note')['data']['libraryId'], 'book-h')
        old = {**note, 'base_version': 1, 'hierarchy_supported': False, 'data': {k: v for k, v in data.items() if k != 'libraryId'}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=old, headers=owner).status_code, 409)
        self.assertEqual(c.put(main.PREFIX + '/records', json={**old, 'hierarchy_supported': True}, headers=owner).status_code, 409)
        self.assertEqual(c.put(main.PREFIX + '/records', json={'kind': 'note', 'id': 'hierarchy-note', 'base_version': 1, 'deleted': True}, headers=owner).status_code, 409)
        self.assertEqual(c.put(main.PREFIX + '/records', json={**note, 'base_version': 1, 'data': {**data, 'libraryId': None}}, headers=owner).status_code, 200)
        for value in ('../bad', '', 123):
            invalid = {**note, 'id': 'bad-placement', 'data': {**data, 'libraryId': value}}
            self.assertEqual(c.put(main.PREFIX + '/records', json=invalid, headers=owner).status_code, 422)

    def test_media_resumable_scoped_and_integrity_checked(self):
        c = self.client
        with main.db() as db:
            for uid, name in (('media-a', 'mediaa'), ('media-b', 'mediab')):
                db.execute('INSERT INTO users VALUES (?,?,?,?,?)', (uid, name, main.PASSWORDS.hash('long-password-123'), 'user', 'approved'))
        a = self.login('mediaa', 'long-password-123')
        b = self.login('mediab', 'long-password-123')
        media_id = 'aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa'
        path = main.PREFIX + '/media/' + media_id
        data = b'a' * main.MEDIA_CHUNK + b'video end'
        spec = {'id': media_id, 'size': len(data), 'sha256': hashlib.sha256(data).hexdigest(), 'media_type': 'video'}
        self.assertEqual(c.post(main.PREFIX + '/media', json=spec).status_code, 401)
        self.assertEqual(c.post(main.PREFIX + '/media', json=spec, headers=a).json()['received'], 0)
        self.assertEqual(c.get(path, headers=b).status_code, 404)
        self.assertEqual(c.get(path + '/chunks/' + str(10 ** 30), headers=a).status_code, 422)
        self.assertEqual(c.put(path + '/chunks/' + str(10 ** 30), headers=a, content=b'x').status_code, 422)
        self.assertEqual(c.get(path + '/chunks/0', headers=a).status_code, 404)
        incomplete = {'kind': 'study', 'id': 'incomplete-session', 'base_version': 0,
                      'data': {'title': 'x', 'startedAt': 1, 'endedAt': 2, 'breakSeconds': 0, 'media': spec}}
        self.assertEqual(c.put(main.PREFIX + '/records', headers=a, json=incomplete).status_code, 400)
        self.assertEqual(c.post(path + '/complete', headers=a).status_code, 409)
        self.assertEqual(c.put(path + '/chunks/1', headers=a, content=b'x').status_code, 409)
        self.assertEqual(c.put(path + '/chunks/0', headers=b, content=b'x').status_code, 404)
        chunk = data[:main.MEDIA_CHUNK]
        self.assertEqual(c.put(path + '/chunks/0', headers=a, content=chunk).json()['received'], len(chunk))
        self.assertEqual(c.put(path + '/chunks/0', headers=a, content=chunk).json()['received'], len(chunk))
        self.assertEqual(c.put(path + '/chunks/0', headers=a, content=b'x' * len(chunk)).status_code, 409)
        self.assertEqual(c.post(main.PREFIX + '/media', json=spec, headers=a).json()['received'], len(chunk))
        self.assertEqual(c.put(path + '/chunks/' + str(len(chunk)), headers=a, content=data[len(chunk):]).status_code, 200)
        self.assertEqual(c.post(path + '/complete', headers=a).json(), {'complete': True})
        self.assertEqual(c.post(path + '/complete', headers=a).json(), {'complete': True})
        record = {'kind': 'study', 'id': 'session-media', 'base_version': 0,
                  'data': {'title': 'x', 'startedAt': 1, 'endedAt': 2, 'breakSeconds': 0, 'media': spec}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=record, headers=b).status_code, 400)
        self.assertEqual(c.put(main.PREFIX + '/records', json=record, headers=a).status_code, 200)
        self.assertEqual(c.get(main.PREFIX + '/records', headers=a).json()['records'][0]['data']['media'], spec)
        old_update = {**record, 'base_version': 1, 'data': {k: v for k, v in record['data'].items() if k != 'media'}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=old_update, headers=a).status_code, 409)
        self.assertEqual(c.put(main.PREFIX + '/records', json={**old_update, 'media_supported': True}, headers=a).status_code, 409)
        old_delete = {'kind': 'study', 'id': 'session-media', 'base_version': 1, 'deleted': True}
        self.assertEqual(c.put(main.PREFIX + '/records', json=old_delete, headers=a).status_code, 409)
        self.assertEqual(c.put(main.PREFIX + '/records', json={**old_update, 'media_supported': True, 'data': {**old_update['data'], 'media': None}}, headers=a).status_code, 200)
        bad = {**record, 'id': 'bad-video', 'data': {**record['data'], 'media': {**spec, 'sha256': 'f' * 64}}}
        self.assertEqual(c.put(main.PREFIX + '/records', json=bad, headers=a).status_code, 400)
        bad['data']['media']['media_type'] = 'image'
        self.assertEqual(c.put(main.PREFIX + '/records', json=bad, headers=a).status_code, 422)
        self.assertEqual(c.get(path + '/chunks/0', headers=a).content, chunk)
        self.assertEqual(c.get(path + '/chunks/' + str(len(chunk)), headers=a).content, data[len(chunk):])
        self.assertEqual(c.get(path + '/chunks/0', headers=b).status_code, 404)
        self.assertEqual(c.delete(path + '/upload', headers=a).status_code, 404)
        self.assertEqual(c.post(main.PREFIX + '/media', json={**spec, 'size': 1}, headers=a).status_code, 409)
        self.assertEqual(c.get(path, headers=a).headers['cache-control'], 'no-store')

    def test_media_bad_hash_quota_and_cancel(self):
        c, h = self.client, self.admin
        media_id = 'bbbbbbbb-bbbb-4bbb-abbb-bbbbbbbbbbbb'
        path = main.PREFIX + '/media/' + media_id
        spec = {'id': media_id, 'size': 3, 'sha256': '0' * 64, 'media_type': 'image'}
        with patch.object(main, 'MEDIA_USER_QUOTA', 2):
            self.assertEqual(c.post(main.PREFIX + '/media', json=spec, headers=h).status_code, 413)
        with patch.object(main.shutil, 'disk_usage', return_value=shutil._ntuple_diskusage(100, 99, 1)):
            self.assertEqual(c.post(main.PREFIX + '/media', json=spec, headers=h).status_code, 507)
        self.assertEqual(c.post(main.PREFIX + '/media', json=spec, headers=h).status_code, 200)
        with patch.object(main.shutil, 'disk_usage', return_value=shutil._ntuple_diskusage(100, 99, 1)):
            self.assertEqual(c.put(path + '/chunks/0', content=b'abc', headers=h).status_code, 507)
        self.assertEqual(c.put(path + '/chunks/0', content=b'abc', headers=h).status_code, 200)
        self.assertEqual(c.post(path + '/complete', headers=h).status_code, 409)
        self.assertEqual(c.get(path + '/chunks/0', headers=h).status_code, 404)
        self.assertEqual(c.delete(path + '/upload', headers=h).status_code, 200)
        self.assertEqual(c.get(path, headers=h).status_code, 404)
        with main.db() as db:
            self.assertEqual(db.execute('SELECT COUNT(*) FROM media_chunks WHERE media_id=?', (media_id,)).fetchone()[0], 0)
        self.assertEqual(c.post(main.PREFIX + '/media', json={**spec, 'size': True}, headers=h).status_code, 422)

    def test_admin_key_creation_never_overwrites(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'key'
            env = {**os.environ, 'NOTEPAD_DB': str(Path(tmp) / 'unused.db'), 'NOTEPAD_KEY_FILE': str(path)}
            command = [sys.executable, 'admin.py', 'init-key']
            result = subprocess.run(command, cwd=str(Path(__file__).parent), env=env, capture_output=True, text=True, timeout=30)
            self.assertEqual(result.returncode, 0, result.stderr)
            key = path.read_bytes()
            Fernet(key.strip())
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
            again = subprocess.run(command, cwd=str(Path(__file__).parent), env=env, capture_output=True, text=True, timeout=30)
            self.assertNotEqual(again.returncode, 0)
            self.assertEqual(path.read_bytes(), key)
            self.assertNotIn(key.strip().decode(), result.stdout + result.stderr + again.stdout + again.stderr)

    def test_process_crash_recovery_for_records_and_uploads(self):
        # Separate disposable DB and processes: this does not simulate a power cut.
        with tempfile.TemporaryDirectory() as tmp:
            key = Path(tmp) / 'key'
            key.write_bytes(Fernet.generate_key())
            env = {**os.environ, 'NOTEPAD_DB': str(Path(tmp) / 'crash.db'), 'NOTEPAD_KEY_FILE': str(key)}
            first = r'''
import hashlib, json, os, sqlite3, time
import main
main.MEDIA_MIN_FREE = 0
main.init_db()
user = {'id': 'crash-user'}
with main.db() as db:
    assert db.execute('PRAGMA synchronous').fetchone()[0] == 2
    db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('crash-user','crashuser','unused','user','approved'))
    db.execute('INSERT INTO sessions VALUES (?,?,?)', (hashlib.sha256(b'fake-token').hexdigest(), 'crash-user', int(time.time())+3600))
    data = json.dumps({'title':'committed','body':'','tags':'','updated':1,'drawingData':None})
    db.execute('INSERT INTO records VALUES (?,?,?,?,?,?)', ('crash-user','note','n1',1,0,data))
media_id = 'aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa'
content = b'a' * main.MEDIA_CHUNK + b'end'
spec = main.MediaInput(id=media_id, size=len(content), sha256=hashlib.sha256(content).hexdigest(), media_type='image')
main.start_media(spec, user)
main.store_media_chunk(user['id'], media_id, 0, content[:main.MEDIA_CHUNK])
# An abrupt process exit while a transaction is open must not commit it.
c = sqlite3.connect(main.DB_PATH)
c.execute('PRAGMA synchronous=FULL')
c.execute('BEGIN IMMEDIATE')
c.execute("UPDATE records SET data='uncommitted' WHERE record_id='n1'")
c.execute('UPDATE media_objects SET received=0')
os._exit(0)
'''
            second = r'''
import os
import main
from fastapi.testclient import TestClient
main.MEDIA_MIN_FREE = 0
headers = {'Authorization':'Bearer fake-token'}
media_id = 'aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa'
path = main.PREFIX + '/media/' + media_id
with TestClient(main.app) as client:
    assert client.get(main.PREFIX + '/records', headers=headers).json()['records'][0]['data']['title'] == 'committed'
    status = client.get(path, headers=headers).json()
    assert status['received'] == main.MEDIA_CHUNK and not status['complete']
    assert client.put(path + '/chunks/' + str(main.MEDIA_CHUNK), headers=headers, content=b'end').status_code == 200
    assert client.post(path + '/complete', headers=headers).status_code == 200
    assert client.get(path + '/chunks/0', headers=headers).content == b'a' * main.MEDIA_CHUNK
    with main.db() as db:
        assert db.execute('PRAGMA integrity_check').fetchone()[0] == 'ok'
os._exit(0)
'''
            third = r'''
import main
from fastapi.testclient import TestClient
headers = {'Authorization':'Bearer fake-token'}
path = main.PREFIX + '/media/aaaaaaaa-aaaa-4aaa-aaaa-aaaaaaaaaaaa'
with TestClient(main.app) as client:
    assert client.get(path, headers=headers).json()['complete'] is True
    assert client.get(path + '/chunks/' + str(main.MEDIA_CHUNK), headers=headers).content == b'end'
    assert client.get(main.PREFIX + '/records', headers=headers).json()['records'][0]['data']['title'] == 'committed'
'''
            for script in (first, second, third):
                proc = subprocess.run([sys.executable, '-c', script], cwd=str(Path(__file__).parent), env=env, capture_output=True, text=True, timeout=30)
                self.assertEqual(proc.returncode, 0, proc.stderr)

    def test_crash_recovery_with_existing_wal_database(self):
        with tempfile.TemporaryDirectory() as tmp:
            key = Path(tmp) / 'key'
            key.write_bytes(Fernet.generate_key())
            env = {**os.environ, 'NOTEPAD_DB': str(Path(tmp) / 'wal.db'), 'NOTEPAD_KEY_FILE': str(key)}
            first = r'''
import os, sqlite3
import main
c = sqlite3.connect(main.DB_PATH)
assert c.execute('PRAGMA journal_mode=WAL').fetchone()[0] == 'wal'
c.close()
main.init_db()
with main.db() as db:
    assert db.execute('PRAGMA synchronous').fetchone()[0] == 2
    db.execute('INSERT INTO users VALUES (?,?,?,?,?)', ('u','waluser','hash','user','approved'))
c = sqlite3.connect(main.DB_PATH)
c.execute('BEGIN IMMEDIATE')
c.execute("UPDATE users SET username='uncommitted' WHERE id='u'")
os._exit(0)
'''
            second = r'''
import main
with main.db() as db:
    assert db.execute('PRAGMA journal_mode').fetchone()[0] == 'wal'
    assert db.execute('PRAGMA synchronous').fetchone()[0] == 2
    assert db.execute('PRAGMA integrity_check').fetchone()[0] == 'ok'
    assert db.execute("SELECT username FROM users WHERE id='u'").fetchone()[0] == 'waluser'
'''
            for script in (first, second):
                proc = subprocess.run([sys.executable, '-c', script], cwd=str(Path(__file__).parent), env=env, capture_output=True, text=True, timeout=30)
                self.assertEqual(proc.returncode, 0, proc.stderr)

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
