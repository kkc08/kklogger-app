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
packages_by_name = {
    item.get("name"): item for item in package_config.get("packages", [])
}
plugins_path = module / ".flutter-plugins-dependencies"
metadata = json.loads(plugins_path.read_text()) if plugins_path.is_file() else {}
plugins = metadata.setdefault("plugins", {})
android_plugins = plugins.setdefault("android", [])

for plugin_name in ("path_provider_android", "shared_preferences_android"):
    package = packages_by_name.get(plugin_name)
    if package is None:
        raise SystemExit(
            f"{plugin_name} is not resolved; declare it in inklus_module/pubspec.yaml"
        )
    root_uri = package.get("rootUri", "")
    parsed = urlparse(root_uri)
    if parsed.scheme == "file":
        package_root = Path(unquote(parsed.path)).resolve()
    else:
        package_root = (package_config_path.parent / unquote(root_uri)).resolve()
    android_project = package_root / "android"
    gradle_kotlin = android_project / "build.gradle.kts"
    if not any((android_project / name).is_file() for name in ("build.gradle", "build.gradle.kts")):
        raise SystemExit(f"{plugin_name} Android project is missing: {package_root}")
    if plugin_name == "shared_preferences_android" and gradle_kotlin.is_file():
        # This plugin's Kotlin DSL script cannot see Flutter's dynamically-added
        # `flutter` extension during script compilation. Pin it to the host SDK.
        gradle_script = gradle_kotlin.read_text()
        patched_script = gradle_script.replace("flutter.compileSdkVersion", "36")
        if patched_script != gradle_script:
            gradle_kotlin.write_text(patched_script)
            print("Patched shared_preferences_android Kotlin DSL compile SDK to host API 36")

    plugin = next(
        (item for item in android_plugins if item.get("name") == plugin_name),
        None,
    )
    if plugin is None:
        plugin = {
            "name": plugin_name,
            "path": str(package_root),
            "dependencies": [],
            "native_build": True,
            "dev_dependency": False,
        }
        android_plugins.append(plugin)
    else:
        plugin.update(path=str(package_root), native_build=True, dev_dependency=False)
        plugin.setdefault("dependencies", [])
    print(f"Ensured native Android plugin registration: {plugin_name} ({package_root})")

plugins_path.write_text(json.dumps(metadata, indent=2) + "\n")
PY

if grep -Eq '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json"; then
  echo "Unexpected jni/jni_flutter dependency remains; libdartjni.so may fail to load in the embedded engine." >&2
  grep -E '"name"[[:space:]]*:[[:space:]]*"(jni|jni_flutter)"' "$TMP/pub-deps.json" >&2 || true
  exit 1
fi
echo "Verified: no jni/libdartjni runtime dependency. Inklus Flutter module is ready. Build with: ./gradlew :app:assembleDebug"
