"""Notepad service: single instance only. Do not expose until deployment review."""
import hashlib
import json
import os
import re
import secrets
import shutil
import sqlite3
import threading
import time
import uuid
from collections import deque
from contextlib import asynccontextmanager, contextmanager
from datetime import date
from pathlib import Path

from argon2 import PasswordHasher
from argon2.exceptions import VerifyMismatchError, InvalidHashError
from cryptography.fernet import Fernet
from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse, Response
from fastapi.exceptions import RequestValidationError
from starlette.concurrency import run_in_threadpool
from pydantic import BaseModel, Field, ValidationError, field_validator

DB_PATH = os.environ.get('NOTEPAD_DB', './data/notepad.db')
KEY_FILE = os.environ.get('NOTEPAD_KEY_FILE', './data/encryption.key')
PASSWORDS = PasswordHasher()
MAX_BODY = 2_000_000
# Provisional limits for the work-in-progress media protocol; not deployment sizing.
MEDIA_CHUNK = 512 * 1024
MEDIA_MAX_FILE = 512 * 1024 * 1024
MEDIA_USER_QUOTA = 2 * 1024 * 1024 * 1024
MEDIA_MIN_FREE = 10 * 1024 * 1024 * 1024
PREFIX = '/api/notepad/v1'
# A single-instance global limit: does not trust spoofable forwarding headers.
_attempts = deque()
_limit_lock = threading.Lock()


@contextmanager
def db():
    con = sqlite3.connect(DB_PATH, timeout=15)
    try:
        con.row_factory = sqlite3.Row
        con.execute('PRAGMA foreign_keys=ON')
        # Do not silently use a non-durable SQLite journal. Never change the
        # journal mode of an existing installation without a reviewed migration.
        if con.execute('PRAGMA journal_mode').fetchone()[0].lower() not in ('delete', 'truncate', 'persist', 'wal'):
            raise RuntimeError('Unsafe database journal mode')
        # Hardware/filesystem failures can still defeat fsync; backups remain essential.
        con.execute('PRAGMA synchronous=FULL')
        with con:
            yield con
    finally:
        con.close()


def init_db():
    Path(DB_PATH).resolve().parent.mkdir(parents=True, exist_ok=True)
    with db() as c:
        c.executescript('''
        CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL,
          password_hash TEXT NOT NULL, role TEXT NOT NULL, status TEXT NOT NULL);
        CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id), expires INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS chat_messages(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          sender_id TEXT NOT NULL REFERENCES users(id),
          recipient_id TEXT REFERENCES users(id),
          body TEXT NOT NULL,
          created_at INTEGER NOT NULL);
        CREATE INDEX IF NOT EXISTS chat_public_recent ON chat_messages(recipient_id,id);
        CREATE INDEX IF NOT EXISTS chat_direct_recent ON chat_messages(sender_id,recipient_id,id);
        CREATE TABLE IF NOT EXISTS records(user_id TEXT NOT NULL REFERENCES users(id), kind TEXT NOT NULL,
          record_id TEXT NOT NULL, version INTEGER NOT NULL, deleted INTEGER NOT NULL, data TEXT,
          PRIMARY KEY(user_id,kind,record_id));
        CREATE TABLE IF NOT EXISTS api_keys(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
          provider TEXT NOT NULL, name TEXT NOT NULL, secret BLOB NOT NULL);
        CREATE TABLE IF NOT EXISTS bots(id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
          name TEXT NOT NULL, token BLOB NOT NULL, key_id TEXT NOT NULL REFERENCES api_keys(id), chats TEXT NOT NULL);
        CREATE TABLE IF NOT EXISTS deliveries(bot_id TEXT NOT NULL, chat_id TEXT NOT NULL, day TEXT NOT NULL,
          PRIMARY KEY(bot_id,chat_id,day));
        CREATE TABLE IF NOT EXISTS media_objects(user_id TEXT NOT NULL REFERENCES users(id), media_id TEXT NOT NULL,
          size INTEGER NOT NULL, digest TEXT NOT NULL, media_type TEXT NOT NULL, received INTEGER NOT NULL DEFAULT 0,
          complete INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(user_id,media_id));
        CREATE TABLE IF NOT EXISTS media_chunks(user_id TEXT NOT NULL, media_id TEXT NOT NULL, offset INTEGER NOT NULL,
          data BLOB NOT NULL, PRIMARY KEY(user_id,media_id,offset),
          FOREIGN KEY(user_id,media_id) REFERENCES media_objects(user_id,media_id) ON DELETE CASCADE);
        ''')


def cipher():
    try:
        return Fernet(Path(KEY_FILE).read_bytes().strip())
    except (OSError, ValueError) as exc:
        raise RuntimeError('Missing or invalid encryption key file') from exc


def password_ok(password):
    if not 12 <= len(password) <= 256:
        raise HTTPException(422, 'Password must contain 12 to 256 characters')


def authenticate_password(stored, password):
    try:
        return PASSWORDS.verify(stored, password)
    except (VerifyMismatchError, InvalidHashError):
        return False


def limit_auth():
    now = time.monotonic()
    with _limit_lock:
        while _attempts and _attempts[0] < now - 60:
            _attempts.popleft()
        if len(_attempts) >= 30:
            raise HTTPException(429, 'Too many authentication attempts; retry later')
        _attempts.append(now)


def user(authorization: str = Header(default='')):
    if not authorization.startswith('Bearer '):
        raise HTTPException(401, 'Sign in required')
    digest = hashlib.sha256(authorization[7:].encode()).hexdigest()
    with db() as c:
        row = c.execute('SELECT u.* FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires>? AND u.status=?', (digest, int(time.time()), 'approved')).fetchone()
    if not row:
        raise HTTPException(401, 'Session expired or invalid')
    return dict(row)


def admin(current=Depends(user)):
    if current['role'] != 'admin':
        raise HTTPException(403, 'Administrator required')
    return current


class Credentials(BaseModel):
    username: str = Field(min_length=3, max_length=64, pattern=r'^[A-Za-z0-9_.-]+$')
    password: str = Field(min_length=1, max_length=256)


class PasswordChange(BaseModel):
    current_password: str = Field(max_length=256)
    new_password: str = Field(max_length=256)


class ChatMessageInput(BaseModel):
    body: str = Field(min_length=1, max_length=4000)
    recipient_id: str | None = Field(default=None, max_length=64)

    @field_validator('body')
    @classmethod
    def validate_body(cls, value):
        value = value.strip()
        if not value:
            raise ValueError('Message cannot be blank')
        return value


class Record(BaseModel):
    kind: str
    id: str = Field(min_length=1, max_length=100, pattern=r'^[A-Za-z0-9_.:-]+$')
    base_version: int = Field(ge=0)
    deleted: bool = False
    media_supported: bool = False
    hierarchy_supported: bool = False
    data: dict | None = None

    @field_validator('kind')
    @classmethod
    def validate_kind(cls, value):
        if value not in ('note', 'calendar', 'library', 'study', 'music'):
            raise ValueError('Unsupported record kind')
        return value


class MediaInput(BaseModel):
    id: str = Field(pattern=r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$')
    size: int = Field(strict=True, gt=0, le=MEDIA_MAX_FILE)
    sha256: str = Field(pattern=r'^[0-9a-f]{64}$')
    media_type: str

    @field_validator('media_type')
    @classmethod
    def validate_media_type(cls, value):
        if value not in ('image', 'video'):
            raise ValueError('Unsupported media type')
        return value


class KeyInput(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    provider: str
    secret: str = Field(min_length=1, max_length=4096)

    @field_validator('provider')
    @classmethod
    def validate_provider(cls, value):
        if value not in ('openrouter', 'nvidia'):
            raise ValueError('Unsupported provider')
        return value


class BotInput(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    token: str = Field(min_length=10, max_length=256, pattern=r'^\d{5,20}:[A-Za-z0-9_-]{20,200}$')
    key_id: str = Field(min_length=1, max_length=100)
    chats: list[str] = Field(min_length=1, max_length=30)

    @field_validator('chats')
    @classmethod
    def validate_chats(cls, values):
        if any(not re.fullmatch(r'-?\d{1,25}', v) for v in values):
            raise ValueError('Chat IDs must be numeric')
        return list(dict.fromkeys(values))


def record_media(record):
    if record.deleted or record.kind not in ('note', 'study') or not isinstance(record.data, dict) or record.data.get('media') is None:
        return None
    try:
        media = MediaInput.model_validate(record.data['media'])
    except ValidationError:
        raise HTTPException(422, 'Invalid media reference') from None
    if media.media_type != ('image' if record.kind == 'note' else 'video'):
        raise HTTPException(422, 'Invalid media reference')
    return media


def validate_record(record):
    if record.kind == 'music':
        if record.deleted:
            return
        data = record.data
        if (not isinstance(data, dict)
                or any(not isinstance(data.get(key), str) or len(data[key]) > limit
                       for key, limit in (('title', 300), ('artist', 300), ('album', 300)))
                or data.get('source', 'local') not in ('local', 'deezer', 'wikimedia')
                or any(not isinstance(data.get(key, ''), str) or len(data.get(key, '')) > limit
                       for key, limit in (('sourceUrl', 1200), ('license', 160), ('licenseUrl', 1200), ('attribution', 1500)))
                or any(data.get(key) and not data[key].startswith('https://')
                       for key in ('sourceUrl', 'licenseUrl'))
                or not isinstance(data.get('durationMs'), int)
                or isinstance(data.get('durationMs'), bool)
                or not 0 <= data['durationMs'] <= 86_400_000):
            raise HTTPException(422, 'Invalid music metadata')
        return
    if record.kind in ('library', 'study'):
        if record.deleted:
            return
        data = record.data
        if not isinstance(data, dict):
            raise HTTPException(422, 'Invalid record data')
        if record.kind == 'library':
            if (not isinstance(data.get('name'), str) or data.get('type') not in ('BOOK', 'CHAPTER', 'SUBTOPIC')
                    or (data.get('parentId') is not None and (not isinstance(data['parentId'], str) or not re.fullmatch(r'[A-Za-z0-9_.:-]{1,100}', data['parentId'])))):
                raise HTTPException(422, 'Invalid library data')
        elif (not isinstance(data.get('title'), str)
              or any(not isinstance(data.get(k), int) or isinstance(data.get(k), bool) or data[k] < 0 for k in ('startedAt', 'endedAt', 'breakSeconds'))):
            raise HTTPException(422, 'Invalid study data')
        return
    if record.deleted:
        if record.kind == 'note':
            return
    elif record.kind == 'note':
        data = record.data
        if (not isinstance(data, dict)
                or any(not isinstance(data.get(field), str) for field in ('title', 'body', 'tags'))
                or not isinstance(data.get('updated'), int) or isinstance(data.get('updated'), bool)
                or (data.get('drawingData') is not None and not isinstance(data.get('drawingData'), str))
                or (data.get('libraryId') is not None and (not isinstance(data['libraryId'], str) or not re.fullmatch(r'[A-Za-z0-9_.:-]{1,100}', data['libraryId'])))):
            raise HTTPException(422, 'Invalid note data')
        return
    match = re.fullmatch(r'(\d{4}-\d{2}-\d{2}):(\d{2})', record.id)
    if not match:
        raise HTTPException(422, 'Calendar ID must be YYYY-MM-DD:HH')
    try:
        date.fromisoformat(match.group(1))
    except ValueError:
        raise HTTPException(422, 'Invalid calendar date')
    if int(match.group(2)) > 23:
        raise HTTPException(422, 'Invalid calendar hour')
    if not record.deleted and (not isinstance(record.data, dict) or not isinstance(record.data.get('text'), str)):
        raise HTTPException(422, 'Calendar text is required')


@asynccontextmanager
async def lifespan(app):
    init_db()
    cipher()  # fail closed on missing encryption key
    # Telegram is sent by an explicitly configured Android phone, not this server.
    yield


app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None, lifespan=lifespan)


@app.exception_handler(RequestValidationError)
async def validation_error(request: Request, exc: RequestValidationError):
    # Pydantic's default error response can echo submitted tokens and passwords.
    return JSONResponse(status_code=422, content={'detail': 'Invalid request'})


@app.middleware('http')
async def limit_body(request: Request, call_next):
    # Stream with a hard limit, including when Content-Length is absent or false.
    chunks = []
    size = 0
    async for chunk in request.stream():
        size += len(chunk)
        if size > MAX_BODY:
            return JSONResponse(status_code=413, content={'detail': 'Request too large'})
        chunks.append(chunk)
    request._body = b''.join(chunks)
    response = await call_next(request)
    response.headers['Cache-Control'] = 'no-store'
    response.headers['X-Content-Type-Options'] = 'nosniff'
    return response


@app.get(PREFIX + '/health')
def health():
    return {'service': 'notepad', 'version': 1}


@app.post(PREFIX + '/auth/register', status_code=202)
def register(item: Credentials):
    limit_auth()
    password_ok(item.password)
    hashed = PASSWORDS.hash(item.password)
    try:
        with db() as c:
            c.execute('INSERT INTO users VALUES (?,?,?,?,?)', (str(uuid.uuid4()), item.username.lower(), hashed, 'user', 'pending'))
    except sqlite3.IntegrityError:
        pass  # Do not reveal whether an account already exists.
    return {'message': 'If this account can be registered, it will await administrator approval.'}


@app.post(PREFIX + '/auth/login')
def login(item: Credentials):
    limit_auth()
    with db() as c:
        row = c.execute('SELECT * FROM users WHERE username=?', (item.username.lower(),)).fetchone()
    # Always do expensive work even if user is missing.
    dummy = '$argon2id$v=19$m=65536,t=3,p=4$ZmFrZXNhbHR2YWx1ZTEyMw$prPIYxBKhj5+1Sn7j8QdEs6lHDx20WNo4/6KGMcNiNg'
    valid = authenticate_password(row['password_hash'] if row else dummy, item.password)
    if not row or not valid or row['status'] != 'approved':
        raise HTTPException(401, 'Invalid credentials or account not approved')
    token = secrets.token_urlsafe(32)
    with db() as c:
        c.execute('INSERT INTO sessions VALUES (?,?,?)', (hashlib.sha256(token.encode()).hexdigest(), row['id'], int(time.time()) + 7 * 86400))
    return {'token': token, 'id': row['id'], 'username': row['username'], 'is_admin': row['role'] == 'admin'}


@app.get(PREFIX + '/auth/session')
def current_session(current=Depends(user)):
    # Never return the bearer token, password hash or another user's identity.
    return {'id': current['id'], 'username': current['username'], 'is_admin': current['role'] == 'admin'}


@app.post(PREFIX + '/auth/logout')
def logout(authorization: str = Header(default=''), current=Depends(user)):
    with db() as c:
        c.execute('DELETE FROM sessions WHERE token_hash=?', (hashlib.sha256(authorization[7:].encode()).hexdigest(),))
    return {'message': 'Signed out'}


@app.post(PREFIX + '/auth/change-password')
def change_password(item: PasswordChange, current=Depends(user)):
    limit_auth()
    if not authenticate_password(current['password_hash'], item.current_password):
        raise HTTPException(401, 'Current password is incorrect')
    password_ok(item.new_password)
    with db() as c:
        c.execute('UPDATE users SET password_hash=? WHERE id=?', (PASSWORDS.hash(item.new_password), current['id']))
        c.execute('DELETE FROM sessions WHERE user_id=?', (current['id'],))
    return {'message': 'Password changed; sign in again on all devices'}


@app.get(PREFIX + '/admin/pending')
def pending(current=Depends(admin)):
    with db() as c:
        return {'users': [dict(r) for r in c.execute("SELECT id,username FROM users WHERE status='pending' ORDER BY username")]}


@app.post(PREFIX + '/admin/users/{user_id}/{decision}')
def decide(user_id: str, decision: str, current=Depends(admin)):
    if decision not in ('approve', 'reject'):
        raise HTTPException(404, 'Unknown decision')
    with db() as c:
        changed = c.execute("UPDATE users SET status=? WHERE id=? AND status='pending' AND role='user'", ('approved' if decision == 'approve' else 'rejected', user_id)).rowcount
    if not changed:
        raise HTTPException(404, 'Pending user not found')
    return {'message': 'Request processed'}


@app.get(PREFIX + '/chat/users')
def chat_users(current=Depends(user)):
    with db() as c:
        rows = c.execute(
            "SELECT id,username FROM users WHERE status='approved' AND id<>? ORDER BY username COLLATE NOCASE",
            (current['id'],),
        ).fetchall()
    return {'users': [dict(row) for row in rows]}


@app.get(PREFIX + '/chat/messages')
def chat_messages(
    peer_id: str | None = None,
    before_id: int = 0,
    limit: int = 100,
    current=Depends(user),
):
    if before_id < 0 or not 1 <= limit <= 200:
        raise HTTPException(422, 'Invalid message page')
    cursor = before_id if before_id else 9_223_372_036_854_775_807
    with db() as c:
        if peer_id is None:
            rows = c.execute(
                """SELECT m.id,m.sender_id,s.username AS sender,m.recipient_id,
                          NULL AS recipient,m.body,m.created_at
                   FROM chat_messages m JOIN users s ON s.id=m.sender_id
                   WHERE m.recipient_id IS NULL AND m.id<? ORDER BY m.id DESC LIMIT ?""",
                (cursor, limit),
            ).fetchall()
        else:
            if peer_id == current['id']:
                raise HTTPException(422, 'Choose another user for a private conversation')
            peer = c.execute("SELECT id FROM users WHERE id=? AND status='approved'", (peer_id,)).fetchone()
            if not peer:
                raise HTTPException(404, 'Approved user not found')
            rows = c.execute(
                """SELECT m.id,m.sender_id,s.username AS sender,m.recipient_id,
                          r.username AS recipient,m.body,m.created_at
                   FROM chat_messages m
                   JOIN users s ON s.id=m.sender_id
                   JOIN users r ON r.id=m.recipient_id
                   WHERE ((m.sender_id=? AND m.recipient_id=?)
                       OR (m.sender_id=? AND m.recipient_id=?)) AND m.id<?
                   ORDER BY m.id DESC LIMIT ?""",
                (current['id'], peer_id, peer_id, current['id'], cursor, limit),
            ).fetchall()
    return {'messages': [dict(row) for row in reversed(rows)]}


@app.post(PREFIX + '/chat/messages', status_code=201)
def send_chat_message(item: ChatMessageInput, current=Depends(user)):
    now = int(time.time() * 1000)
    with db() as c:
        if item.recipient_id is not None:
            if item.recipient_id == current['id']:
                raise HTTPException(422, 'Choose another user for a private conversation')
            recipient = c.execute(
                "SELECT id,username FROM users WHERE id=? AND status='approved'",
                (item.recipient_id,),
            ).fetchone()
            if not recipient:
                raise HTTPException(404, 'Approved user not found')
        recent = c.execute(
            'SELECT COUNT(*) FROM chat_messages WHERE sender_id=? AND created_at>=?',
            (current['id'], now - 60_000),
        ).fetchone()[0]
        if recent >= 30:
            raise HTTPException(429, 'Too many messages; wait a minute before sending more')
        message_id = c.execute(
            'INSERT INTO chat_messages(sender_id,recipient_id,body,created_at) VALUES (?,?,?,?)',
            (current['id'], item.recipient_id, item.body, now),
        ).lastrowid
    return {
        'id': message_id,
        'sender_id': current['id'],
        'sender': current['username'],
        'recipient_id': item.recipient_id,
        'recipient': recipient['username'] if item.recipient_id is not None else None,
        'body': item.body,
        'created_at': now,
    }


@app.get(PREFIX + '/capabilities')
def capabilities(current=Depends(user)):
    return {'note_hierarchy': 1, 'music_library': 1, 'user_chat': 1}


@app.get(PREFIX + '/records')
def records(current=Depends(user)):
    with db() as c:
        rows = c.execute('SELECT kind, record_id, version, deleted, data FROM records WHERE user_id=? ORDER BY kind,record_id', (current['id'],)).fetchall()
    return {'records': [{'kind': r['kind'], 'id': r['record_id'], 'version': r['version'], 'deleted': bool(r['deleted']), 'data': json.loads(r['data']) if r['data'] else None} for r in rows]}


@app.put(PREFIX + '/records')
def put_record(item: Record, current=Depends(user)):
    validate_record(item)
    media = record_media(item)
    if not item.deleted and item.data is None:
        raise HTTPException(422, 'Record data is required')
    raw = json.dumps(item.data, ensure_ascii=False, separators=(',', ':')) if not item.deleted else None
    if raw and len(raw.encode()) > 500_000:
        raise HTTPException(413, 'Record too large')
    with db() as c:
        c.execute('BEGIN IMMEDIATE')
        if media:
            obj = c.execute('SELECT size,digest,media_type,complete FROM media_objects WHERE user_id=? AND media_id=?', (current['id'], media.id)).fetchone()
            if not obj or not obj['complete'] or (obj['size'], obj['digest'], obj['media_type']) != (media.size, media.sha256, media.media_type):
                raise HTTPException(400, 'Media reference is unavailable')
        old = c.execute('SELECT version,data FROM records WHERE user_id=? AND kind=? AND record_id=?', (current['id'], item.kind, item.id)).fetchone()
        # Older clients omit fields entirely and could silently erase them.
        old_data = json.loads(old['data']) if old and old['data'] else {}
        if old_data.get('media') is not None:
            if not item.media_supported or (not item.deleted and (not isinstance(item.data, dict) or 'media' not in item.data)):
                raise HTTPException(409, 'Update the app before changing a record with an attachment')
        if item.kind == 'note' and old_data.get('libraryId') is not None:
            if not item.hierarchy_supported or (not item.deleted and (not isinstance(item.data, dict) or 'libraryId' not in item.data)):
                raise HTTPException(409, 'Update the app before changing an organized note')
        version = old['version'] if old else 0
        if version != item.base_version:
            raise HTTPException(409, 'Record changed on another device; sync again to resolve')
        version += 1
        c.execute('INSERT INTO records VALUES (?,?,?,?,?,?) ON CONFLICT(user_id,kind,record_id) DO UPDATE SET version=excluded.version, deleted=excluded.deleted, data=excluded.data', (current['id'], item.kind, item.id, version, int(item.deleted), raw))
    return {'version': version}


# Work-in-progress protocol: upload IDs and offsets are supplied by the client so
# retries do not create duplicates. Objects are isolated by authenticated user.
# No automatic deletion of completed objects is implemented yet.
@app.post(PREFIX + '/media')
def start_media(item: MediaInput, current=Depends(user)):
    with db() as c:
        c.execute('BEGIN IMMEDIATE')
        old = c.execute('SELECT * FROM media_objects WHERE user_id=? AND media_id=?', (current['id'], item.id)).fetchone()
        if old:
            if (old['size'], old['digest'], old['media_type']) != (item.size, item.sha256, item.media_type):
                raise HTTPException(409, 'Media ID already used with different content')
            return {'id': item.id, 'received': old['received'], 'complete': bool(old['complete']), 'chunk_size': MEDIA_CHUNK}
        count, used = c.execute('SELECT COUNT(*), COALESCE(SUM(size),0) FROM media_objects WHERE user_id=?', (current['id'],)).fetchone()
        if count >= 10000 or used + item.size > MEDIA_USER_QUOTA:
            raise HTTPException(413, 'Media quota exceeded')
        # Reserve headroom for all outstanding uploads plus SQLite/journal growth.
        outstanding = c.execute('SELECT COALESCE(SUM(size-received),0) FROM media_objects WHERE complete=0').fetchone()[0]
        if shutil.disk_usage(Path(DB_PATH).resolve().parent).free < MEDIA_MIN_FREE + 2 * (outstanding + item.size):
            raise HTTPException(507, 'Insufficient server storage for media')
        c.execute('INSERT INTO media_objects(user_id,media_id,size,digest,media_type) VALUES (?,?,?,?,?)',
                  (current['id'], item.id, item.size, item.sha256, item.media_type))
    return {'id': item.id, 'received': 0, 'complete': False, 'chunk_size': MEDIA_CHUNK}


@app.get(PREFIX + '/media/{media_id}')
def media_status(media_id: str, current=Depends(user)):
    with db() as c:
        row = c.execute('SELECT size,digest,media_type,received,complete FROM media_objects WHERE user_id=? AND media_id=?', (current['id'], media_id)).fetchone()
    if not row:
        raise HTTPException(404, 'Media not found')
    return {'id': media_id, 'size': row['size'], 'sha256': row['digest'], 'media_type': row['media_type'],
            'received': row['received'], 'complete': bool(row['complete']), 'chunk_size': MEDIA_CHUNK}


@app.put(PREFIX + '/media/{media_id}/chunks/{offset}')
async def put_media_chunk(media_id: str, offset: int, request: Request, current=Depends(user)):
    if not 0 <= offset <= MEDIA_MAX_FILE:
        raise HTTPException(422, 'Invalid offset')
    data = await request.body()
    if not data or len(data) > MEDIA_CHUNK:
        raise HTTPException(413, 'Invalid chunk size')
    return await run_in_threadpool(store_media_chunk, current['id'], media_id, offset, data)


def store_media_chunk(user_id, media_id, offset, data):
    with db() as c:
        c.execute('BEGIN IMMEDIATE')
        obj = c.execute('SELECT * FROM media_objects WHERE user_id=? AND media_id=?', (user_id, media_id)).fetchone()
        if not obj:
            raise HTTPException(404, 'Media not found')
        existing = c.execute('SELECT data FROM media_chunks WHERE user_id=? AND media_id=? AND offset=?', (user_id, media_id, offset)).fetchone()
        if existing:
            if bytes(existing['data']) != data:
                raise HTTPException(409, 'Chunk differs from previously uploaded data')
            return {'received': obj['received']}
        if obj['complete'] or offset != obj['received'] or len(data) != min(MEDIA_CHUNK, obj['size'] - offset):
            raise HTTPException(409, 'Unexpected chunk offset or length')
        if shutil.disk_usage(Path(DB_PATH).resolve().parent).free < MEDIA_MIN_FREE + 2 * len(data):
            raise HTTPException(507, 'Insufficient server storage for media')
        c.execute('INSERT INTO media_chunks VALUES (?,?,?,?)', (user_id, media_id, offset, data))
        c.execute('UPDATE media_objects SET received=received+? WHERE user_id=? AND media_id=?', (len(data), user_id, media_id))
    return {'received': offset + len(data)}


@app.post(PREFIX + '/media/{media_id}/complete')
def complete_media(media_id: str, current=Depends(user)):
    with db() as c:
        c.execute('BEGIN IMMEDIATE')
        obj = c.execute('SELECT * FROM media_objects WHERE user_id=? AND media_id=?', (current['id'], media_id)).fetchone()
        if not obj:
            raise HTTPException(404, 'Media not found')
        if obj['complete']:
            return {'complete': True}
        if obj['received'] != obj['size']:
            raise HTTPException(409, 'Upload is incomplete')
        digest = hashlib.sha256()
        offset = 0
        for row in c.execute('SELECT offset,data FROM media_chunks WHERE user_id=? AND media_id=? ORDER BY offset', (current['id'], media_id)):
            if row['offset'] != offset:
                raise HTTPException(409, 'Upload has missing chunks')
            chunk = bytes(row['data'])
            digest.update(chunk)
            offset += len(chunk)
        if offset != obj['size'] or digest.hexdigest() != obj['digest']:
            raise HTTPException(409, 'Media integrity check failed')
        c.execute('UPDATE media_objects SET complete=1 WHERE user_id=? AND media_id=?', (current['id'], media_id))
    return {'complete': True}


@app.get(PREFIX + '/media/{media_id}/chunks/{offset}')
def get_media_chunk(media_id: str, offset: int, current=Depends(user)):
    if not 0 <= offset <= MEDIA_MAX_FILE:
        raise HTTPException(422, 'Invalid offset')
    with db() as c:
        row = c.execute('''SELECT m.size,m.digest,m.media_type,ch.data FROM media_objects m
          JOIN media_chunks ch ON ch.user_id=m.user_id AND ch.media_id=m.media_id
          WHERE m.user_id=? AND m.media_id=? AND m.complete=1 AND ch.offset=?''', (current['id'], media_id, offset)).fetchone()
    if not row:
        raise HTTPException(404, 'Media not found')
    return Response(content=bytes(row['data']), media_type='application/octet-stream')


@app.delete(PREFIX + '/media/{media_id}/upload')
def cancel_media_upload(media_id: str, current=Depends(user)):
    with db() as c:
        c.execute('BEGIN IMMEDIATE')
        if not c.execute('DELETE FROM media_objects WHERE user_id=? AND media_id=? AND complete=0', (current['id'], media_id)).rowcount:
            raise HTTPException(404, 'Incomplete upload not found')
    return {'cancelled': True}


@app.get(PREFIX + '/restore/secrets')
def restore_secrets(current=Depends(user)):
    # Deliberate account-scoped export: the owner opted in to restore on login.
    # Never log or expose upstream decryption exceptions or other users' values.
    with db() as c:
        key_rows = c.execute('SELECT id,secret FROM api_keys WHERE user_id=?', (current['id'],)).fetchall()
        bot_rows = c.execute('SELECT id,name,token,chats FROM bots WHERE user_id=?', (current['id'],)).fetchall()
    try:
        f = cipher()
        key_values = [{'id': r['id'], 'secret': f.decrypt(r['secret']).decode('utf-8')} for r in key_rows]
        bot_values = [{'id': r['id'], 'name': r['name'], 'token': f.decrypt(r['token']).decode('utf-8'), 'chats': json.loads(r['chats'])} for r in bot_rows]
    except Exception:
        raise HTTPException(503, 'Unable to restore account secrets; contact the administrator') from None
    return {'keys': key_values, 'bots': bot_values}


@app.get(PREFIX + '/keys')
def keys(current=Depends(user)):
    with db() as c:
        return {'keys': [dict(r) for r in c.execute('SELECT id,name,provider FROM api_keys WHERE user_id=? ORDER BY name', (current['id'],))]}


@app.post(PREFIX + '/keys')
def add_key(item: KeyInput, current=Depends(user)):
    key_id = str(uuid.uuid4())
    with db() as c:
        c.execute('INSERT INTO api_keys VALUES (?,?,?,?,?)', (key_id, current['id'], item.provider, item.name, cipher().encrypt(item.secret.encode())))
    return {'id': key_id}


@app.delete(PREFIX + '/keys/{key_id}')
def delete_key(key_id: str, current=Depends(user)):
    with db() as c:
        if c.execute('SELECT 1 FROM bots WHERE user_id=? AND key_id=?', (current['id'], key_id)).fetchone():
            raise HTTPException(409, 'Remove bots using this key first')
        changed = c.execute('DELETE FROM api_keys WHERE id=? AND user_id=?', (key_id, current['id'])).rowcount
    if not changed:
        raise HTTPException(404, 'Key not found')
    return {'message': 'Key removed'}


@app.get(PREFIX + '/bots')
def bots(current=Depends(user)):
    with db() as c:
        return {'bots': [{**dict(r), 'chats': json.loads(r['chats'])} for r in c.execute('SELECT id,name,key_id,chats FROM bots WHERE user_id=? ORDER BY name', (current['id'],))]}


@app.post(PREFIX + '/bots')
def add_bot(item: BotInput, current=Depends(user)):
    bot_id = str(uuid.uuid4())
    with db() as c:
        if not c.execute('SELECT 1 FROM api_keys WHERE id=? AND user_id=?', (item.key_id, current['id'])).fetchone():
            raise HTTPException(400, 'Select one of your existing keys')
        c.execute('INSERT INTO bots VALUES (?,?,?,?,?,?)', (bot_id, current['id'], item.name, cipher().encrypt(item.token.encode()), item.key_id, json.dumps(item.chats)))
    return {'id': bot_id}


@app.delete(PREFIX + '/bots/{bot_id}')
def delete_bot(bot_id: str, current=Depends(user)):
    with db() as c:
        changed = c.execute('DELETE FROM bots WHERE id=? AND user_id=?', (bot_id, current['id'])).rowcount
        if changed:
            c.execute('DELETE FROM deliveries WHERE bot_id=?', (bot_id,))
    if not changed:
        raise HTTPException(404, 'Bot not found')
    return {'message': 'Bot removed'}
