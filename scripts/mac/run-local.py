#!/usr/bin/env python3
"""Launch the local Debug app; keep the App Check credential outside the bundle."""
import json
import os
import sys
import plistlib
from pathlib import Path
import uuid
import subprocess

root = Path(__file__).resolve().parents[2]
bundle = Path(os.environ.get('ROTAM_MAC_APP', str(root / 'dist/mac/Rotam-Development.app')))
if not bundle.is_absolute():
    bundle = root / bundle
app = bundle / 'Contents/MacOS/Rotam'
if not app.is_file():
    raise SystemExit('Önce Mac geliştirme uygulamasını derle: bash scripts/mac/build-development.sh')
info = plistlib.loads((bundle / 'Contents/Info.plist').read_bytes())
is_development = info.get('CFBundleIdentifier') == 'com.nihadmehdiyev.rotam.mac.development'
registration = root / ('.toolchain/mac-development-appcheck-registration.json' if is_development else '.toolchain/mac-appcheck-registration.json')
environment = os.environ.copy()
if registration.is_file():
    result = json.loads(registration.read_text())
    token = result.get('result')
    if result.get('status') != 'success' or not isinstance(token, str):
        raise SystemExit('Yerel App Check kaydı geçerli değil. Geliştirme kurulumunu kontrol et.')
    uuid.UUID(token)
    environment['AppCheckDebugToken'] = token
if not sys.argv[1:] and is_development:
    # Prefer the installed copy: opening both paths at once would contend for
    # the same Firebase disk cache under the same application identity.
    installed = Path('/Applications/Rotam.app')
    if 'ROTAM_MAC_APP' not in os.environ and installed.is_dir():
        installed_info = plistlib.loads((installed / 'Contents/Info.plist').read_bytes())
        if installed_info.get('CFBundleIdentifier') == info.get('CFBundleIdentifier'):
            bundle = installed
            app = bundle / 'Contents/MacOS/Rotam'
    # Bootstrap without requesting microphone access under the terminal's TCC
    # identity, then let Launch Services launch the application as itself.
    subprocess.run([str(app), '-bootstrap-development'], env=environment, check=True)
    subprocess.run(['/usr/bin/open', str(bundle)], check=True)
else:
    os.execve(str(app), [str(app), *sys.argv[1:]], environment)
