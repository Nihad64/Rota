#!/bin/bash
# A provisioned, sandboxed local Catalyst variant for a Personal Team.
set -euo pipefail
repo_root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$repo_root"
# The iOS simulator also runs a process named Rotam; only the Mac executable blocks replacement.
if pgrep -f '/Contents/MacOS/Rotam($| )' >/dev/null; then
 echo 'Rotam açık. Geliştirme paketini yeniden derlemeden önce kapat.' >&2
 exit 1
fi
build_lock="$repo_root/.toolchain/mac-build.lock"
mkdir -p "$repo_root/.toolchain"
if ! mkdir "$build_lock" 2>/dev/null; then
 echo 'Mac derlemesi zaten çalışıyor. Aynı çıktı dizinine ikinci derleme başlatılmadı.' >&2
 exit 1
fi
trap 'rmdir "$build_lock" 2>/dev/null || true' EXIT
swift scripts/mac/prepare-development.swift
xcodebuild -quiet -project .toolchain/MacProfileCheck/Rotam.xcodeproj -scheme Rotam \
 -destination "platform=macOS,variant=Mac Catalyst,arch=$(uname -m)" \
 -configuration Debug -derivedDataPath .toolchain/RotamMacProfile \
 -clonedSourcePackagesDirPath .toolchain/RotamMac/SourcePackages \
 -onlyUsePackageVersionsFromResolvedFile -allowProvisioningUpdates build
staged="$(mktemp -d "$repo_root/.toolchain/mac-development.XXXXXX")"
ditto .toolchain/RotamMacProfile/Build/Products/Debug-maccatalyst/Rotam.app "$staged/Rotam-Development.app"
codesign --verify --deep --strict "$staged/Rotam-Development.app"
mkdir -p dist/mac
if [[ -d dist/mac/Rotam-Development.app ]]; then
 mv dist/mac/Rotam-Development.app "$staged/Previous.app"
fi
mv "$staged/Rotam-Development.app" dist/mac/Rotam-Development.app
echo 'Profille imzalanmış Mac geliştirme paketi hazır: dist/mac/Rotam-Development.app'
