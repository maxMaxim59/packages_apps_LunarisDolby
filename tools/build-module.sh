#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TEMPLATE="$ROOT/module"
APK="${1:?Usage: build-module.sh <LunarisDolby.apk> [output.zip]}"
OUTPUT="${2:-$ROOT/dist/v4a_lunaris_dolby_sweet.zip}"
STAGING="$(mktemp -d)"

cleanup() {
    rm -rf "$STAGING"
}
trap cleanup EXIT

[[ -f "$APK" ]] || {
    echo "APK not found: $APK" >&2
    exit 1
}

mkdir -p "$(dirname "$OUTPUT")"
OUTPUT="$(cd "$(dirname "$OUTPUT")" && pwd)/$(basename "$OUTPUT")"
cp -a "$TEMPLATE/." "$STAGING/"
mkdir -p "$STAGING/system/system_ext/priv-app/LunarisDolby"
cp "$APK" "$STAGING/system/system_ext/priv-app/LunarisDolby/LunarisDolby.apk"

chmod 0755 "$STAGING/customize.sh" "$STAGING/post-fs-data.sh" "$STAGING/uninstall.sh"
(
    cd "$STAGING"
    zip -qr9 "$OUTPUT" .
)

echo "Created $OUTPUT"
