#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULE="$ROOT/inklus_module"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

if ! command -v flutter >/dev/null 2>&1; then
  echo "Flutter SDK is required. Install Flutter 3.50 (Dart 3.13) and add flutter to PATH." >&2
  exit 1
fi

if [[ ! -f "$MODULE/.android/include_flutter.groovy" ]]; then
  flutter create --template=module --project-name=inklus_module "$TMP/inklus_module"
  mkdir -p "$MODULE/.android"
  cp -a "$TMP/inklus_module/.android/." "$MODULE/.android/"
fi

(cd "$MODULE" && flutter pub get)
echo "Inklus Flutter module is ready. Build Notepad with: ./gradlew :app:assembleDebug"
