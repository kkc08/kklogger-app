"""Local administration. Run as the service account with the same config environment."""
import argparse
import getpass
import re
import sys
import uuid
from pathlib import Path

from cryptography.fernet import Fernet
import main


def read_new_password():
    password = getpass.getpass('New password (at least 12 characters): ')
    again = getpass.getpass('Repeat password: ')
    if password != again or len(password) < 12 or len(password) > 256:
        sys.exit('Passwords do not match or do not meet length requirements.')
    return main.PASSWORDS.hash(password)


def main_cli():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['init-key', 'bootstrap-admin', 'reset-admin'])
    parser.add_argument('--username', help='Admin username (not a password)')
    args = parser.parse_args()
    if args.action == 'init-key':
        path = Path(main.KEY_FILE)
        path.parent.mkdir(parents=True, exist_ok=True)
        # Exclusive creation; never overwrite an existing key.
        import os
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, 'wb') as f:
            f.write(Fernet.generate_key() + b'\n')
            f.flush()
            os.fsync(f.fileno())
        parent_fd = os.open(path.parent, os.O_RDONLY | os.O_DIRECTORY)
        try:
            os.fsync(parent_fd)
        finally:
            os.close(parent_fd)
        print('Encryption key created. Back it up separately and securely.')
        return
    if not args.username or not re.fullmatch(r'[A-Za-z0-9_.-]{3,64}', args.username):
        sys.exit('Provide --username with 3–64 letters, digits, dots, dashes or underscores.')
    main.init_db()
    main.cipher()
    if args.action == 'bootstrap-admin':
        with main.db() as c:
            if c.execute("SELECT 1 FROM users WHERE role='admin'").fetchone():
                sys.exit('An administrator already exists; bootstrap refused.')
        password = read_new_password()
        with main.db() as c:
            c.execute('BEGIN IMMEDIATE')
            if c.execute("SELECT 1 FROM users WHERE role='admin'").fetchone():
                sys.exit('An administrator already exists; bootstrap refused.')
            c.execute('INSERT INTO users VALUES (?,?,?,?,?)', (str(uuid.uuid4()), args.username.lower(), password, 'admin', 'approved'))
        print('Administrator created.')
    else:
        with main.db() as c:
            row = c.execute("SELECT id FROM users WHERE username=? AND role='admin'", (args.username.lower(),)).fetchone()
        if not row:
            sys.exit('Administrator not found.')
        password = read_new_password()
        with main.db() as c:
            c.execute('UPDATE users SET password_hash=? WHERE id=?', (password, row['id']))
            c.execute('DELETE FROM sessions WHERE user_id=?', (row['id'],))
        print('Administrator password reset; all their sessions revoked.')


if __name__ == '__main__':
    main_cli()
