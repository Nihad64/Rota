#!/bin/bash
# Local development preview. This is not a notarized distribution build.
set -euo pipefail

repo_root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$repo_root"
derived="$repo_root/.toolchain/RotamMac"
output="$repo_root/dist/mac/Rotam.app"

if pgrep -x Rotam >/dev/null; then
  echo 'Rotam açık. Uygulamadan çıkıp bu komutu yeniden çalıştır.' >&2
  exit 1
fi

xcodebuild -version
xcodebuild -quiet -project ios/Rotam.xcodeproj -scheme Rotam \
  -destination "platform=macOS,variant=Mac Catalyst,arch=$(uname -m)" \
  -configuration Debug -derivedDataPath "$derived" \
  -onlyUsePackageVersionsFromResolvedFile CODE_SIGNING_ALLOWED=NO build

mkdir -p "$repo_root/dist/mac"
ditto "$derived/Build/Products/Debug-maccatalyst/Rotam.app" "$output"
# Ad-hoc builds cannot access the provisioned shared widget container.
/usr/libexec/PlistBuddy -c 'Add :RotamLocalPreview bool true' "$output/Contents/Info.plist"
# Local ad-hoc signing seals the executable and embedded code. Production
# entitlements stay in MacSigning; Apple services need a developer-signed build.
codesign --force --deep --sign - "$output"
codesign --verify --deep --strict "$output"
echo "Yerel Mac geliştirme uygulaması hazır: $output"
echo 'Açmak için: open dist/mac/Rotam.app'
