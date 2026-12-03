#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile
import sys

root = Path(sys.argv[1])
out = root / "Notepad-current-app-source.zip"
root_files = [
    "README.md", "BUILDING.md", "BUILD-TOOLS-REPORT.md", "GITHUB-ACTIONS-APK.md", "CHANGELOG.md", "LICENSE", "build.gradle.kts",
    "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat",
    ".github/workflows/android-apk.yml",
]
source_dirs = ["app", "gradle", "inklus_module", "scripts", "third_party/twig"]
excluded = {".git", ".dart_tool", ".android", ".ios", "build", "coverage", "node_modules"}
files = set()
for name in root_files:
    path = root / name
    if path.is_file():
        files.add(path)
for name in source_dirs:
    directory = root / name
    if not directory.is_dir():
        continue
    for path in directory.rglob("*"):
        if path.is_file() and not any(part in excluded for part in path.relative_to(root).parts):
            if path == out or path.suffix.lower() in {".apk", ".aab", ".zip"}:
                continue
            files.add(path)
with ZipFile(out, "w", ZIP_DEFLATED, compresslevel=8) as archive:
    for path in sorted(files):
        archive.write(path, Path("Notepad-current-app") / path.relative_to(root))
print(f"Created {out} ({out.stat().st_size:,} bytes; {len(files)} files)")
PY
