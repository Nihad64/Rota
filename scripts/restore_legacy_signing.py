"""Restore a signing identity supplied through a trusted CI secret.

Never recover a private key or passwords from Git history. Historical exposure
requires coordinated key rotation; changing a keystore password cannot revoke it.
Pull requests use an ephemeral review identity and never receive signing secrets.
"""
import base64
import os
from pathlib import Path

encoded = os.environ.get('ROTAM_SIGNING_KEYSTORE_BASE64', '')
password = os.environ.get('ROTAM_STORE_PASSWORD', '')
key_password = os.environ.get('ROTAM_KEY_PASSWORD', password)
if not encoded or not password:
    print('No trusted signing secret supplied; release signing is unavailable.')
    raise SystemExit(0)
if os.environ.get('GITHUB_EVENT_NAME') == 'pull_request':
    raise SystemExit('Production signing credentials must not be provided to pull requests.')
try:
    data = base64.b64decode(encoded, validate=True)
except ValueError:
    raise SystemExit('Signing secret encoding is invalid.') from None
if not 1024 <= len(data) <= 1024 * 1024 or any('\n' in s or '\r' in s for s in (password,key_password)):
    raise SystemExit('Signing secret format is invalid.')
key = Path('rotam-stable.jks')
key.write_bytes(data)
key.chmod(0o600)
# Gradle reads passwords from the process environment; never write them to source.
print('Trusted signing material restored in the ephemeral runner.')
