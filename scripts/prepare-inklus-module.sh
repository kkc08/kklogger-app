#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULE="$ROOT/inklus_module"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

if ! command -v flutter >/dev/null 2>&1; then
  echo "Flutter SDK is required. Install Flutter 3.50.1 (Dart 3.14) and add flutter to PATH." >&2
  exit 1
fi

if [[ ! -f "$MODULE/.android/include_flutter.groovy" ]]; then
  flutter create --template=module --project-name=inklus_module "$TMP/inklus_module"
  mkdir -p "$MODULE/.android"
  cp -a "$TMP/inklus_module/.android/." "$MODULE/.android/"
fi

(cd "$MODULE" && flutter pub get && flutter pub deps --json > "$TMP/pub-deps.json")
if grep -Eq '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json"; then
  echo "Unexpected jni/jni_flutter dependency remains; libdartjni.so may fail to load in the embedded engine." >&2
  grep -E '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json" >&2 || true
  exit 1
fi
echo "Verified: no jni/libdartjni runtime dependency. Inklus Flutter module is ready. Build with: ./gradlew :app:assembleDebug"
