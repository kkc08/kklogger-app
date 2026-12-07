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

# path_provider_android is required by the embedded Kelivo entrypoint. Flutter's
# plugin loader consumes .flutter-plugins-dependencies, not package_config.json;
# make sure the resolved Android implementation is present in that native-plugin
# registry even when the pub override/direct dependency was omitted by tooling.
python3 - "$MODULE" <<'PY'
import json
import sys
from pathlib import Path
from urllib.parse import unquote, urlparse

module = Path(sys.argv[1])
package_config_path = module / ".dart_tool/package_config.json"
if not package_config_path.is_file():
    raise SystemExit(f"Missing Flutter package config: {package_config_path}")
package_config = json.loads(package_config_path.read_text())
package = next(
    (item for item in package_config.get("packages", [])
     if item.get("name") == "path_provider_android"),
    None,
)
if package is None:
    raise SystemExit("path_provider_android is not resolved; declare it in inklus_module/pubspec.yaml")
root_uri = package.get("rootUri", "")
parsed = urlparse(root_uri)
if parsed.scheme == "file":
    package_root = Path(unquote(parsed.path)).resolve()
else:
    package_root = (package_config_path.parent / unquote(root_uri)).resolve()
if not (package_root / "android" / "build.gradle").is_file():
    raise SystemExit(f"path_provider_android Android project is missing: {package_root}")

plugins_path = module / ".flutter-plugins-dependencies"
metadata = json.loads(plugins_path.read_text()) if plugins_path.is_file() else {}
plugins = metadata.setdefault("plugins", {})
android_plugins = plugins.setdefault("android", [])
plugin = next(
    (item for item in android_plugins if item.get("name") == "path_provider_android"),
    None,
)
if plugin is None:
    plugin = {
        "name": "path_provider_android",
        "path": str(package_root),
        "dependencies": [],
        "native_build": True,
        "dev_dependency": False,
    }
    android_plugins.append(plugin)
else:
    plugin.update(path=str(package_root), native_build=True, dev_dependency=False)
    plugin.setdefault("dependencies", [])
plugins_path.write_text(json.dumps(metadata, indent=2) + "\n")
print(f"Ensured native Android plugin registration: path_provider_android ({package_root})")
PY

if grep -Eq '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json"; then
  echo "Unexpected jni/jni_flutter dependency remains; libdartjni.so may fail to load in the embedded engine." >&2
  grep -E '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json" >&2 || true
  exit 1
fi
echo "Verified: no jni/libdartjni runtime dependency. Inklus Flutter module is ready. Build with: ./gradlew :app:assembleDebug"
