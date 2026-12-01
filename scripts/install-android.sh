#!/bin/bash
# Updating an existing package must never uninstall or clear its data.
set -euo pipefail
repo_root="$(cd "$(dirname "$0")/.." && pwd)"
apk="${1:-$repo_root/dist/Rotam-3.7.1.apk}"
sdk="$repo_root/.toolchain/android-sdk"
device_args=()
if [[ -n "${ANDROID_SERIAL:-}" ]]; then device_args=(-s "$ANDROID_SERIAL"); else device_args=(-d); fi
identity="$($sdk/build-tools/35.0.0/aapt dump badging "$apk" | head -1)"
if [[ "$identity" != "package: name='com.rota.app' "* ]]; then
 echo 'Kurulum durduruldu: üretim Rotam kimliği olmayan paket seçildi.' >&2
 exit 1
fi
"$sdk/platform-tools/adb" "${device_args[@]}" install -r "$apk"
"$sdk/platform-tools/adb" "${device_args[@]}" shell am start -n com.rota.app/com.nihad64.rotam.MainActivity
