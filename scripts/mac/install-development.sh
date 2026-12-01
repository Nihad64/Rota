#!/bin/bash
# Install the verified local build without changing its identity or user data.
set -euo pipefail
repo_root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$repo_root"
source_app="$repo_root/dist/mac/Rotam-Development.app"
destination='/Applications/Rotam.app'
# The iOS simulator also runs a process named Rotam; only the Mac executable blocks replacement.
if pgrep -f '/Contents/MacOS/Rotam($| )' >/dev/null; then
 echo 'Kurulumdan önce Rotam uygulamasından çık.' >&2
 exit 1
fi
codesign --verify --deep --strict "$source_app"
source_id=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$source_app/Contents/Info.plist")
if [[ "$source_id" != 'com.nihadmehdiyev.rotam.mac.development' ]]; then
 echo 'Kurulum durduruldu: mevcut Mac kimliğine ait olmayan paket seçildi.' >&2
 exit 1
fi
if [[ -d "$destination" ]]; then
 existing_id=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$destination/Contents/Info.plist")
 if [[ "$existing_id" != 'com.nihadmehdiyev.rotam.mac.development' ]]; then
  echo 'Uygulamalar klasöründe farklı kimlikli Rotam var; otomatik değiştirilmedi.' >&2
  exit 1
 fi
fi
staged="$(mktemp -d /Applications/.Rotam-install.XXXXXX)"
trap 'rmdir "$staged" 2>/dev/null || true' EXIT
ditto "$source_app" "$staged/Rotam.app"
codesign --verify --deep --strict "$staged/Rotam.app"
if [[ -d "$destination" ]]; then
 backup="$repo_root/.toolchain/mac-install-backups/$(date +%Y%m%d-%H%M%S)"
 mkdir -p "$backup"
 mv "$destination" "$backup/Rotam.app"
fi
mv "$staged/Rotam.app" "$destination"
echo 'Rotam kuruldu: /Applications/Rotam.app'
