# Build the Android APK from this source ZIP

This repository is the source for the Notepad Android app. The Inklus drawing editor is embedded as a Flutter module. The module's generated Android wrapper and downloaded package cache are intentionally not shipped in the ZIP; the preparation command creates them locally. For detailed exact versions, recommended low-cost computer specs, network/storage needs, and common compiler setup failures, see [`BUILD-TOOLS-REPORT.md`](BUILD-TOOLS-REPORT.md).

## 1. Install the build tools

Install these before building:

- **JDK 17** (set `JAVA_HOME` and make sure `java` is on `PATH`).
- **Flutter 3.50.1 stable**, including its matching Dart SDK, and add `flutter/bin` to `PATH`.
- **Android SDK Platforms 34 and 36**, **Android SDK Build-Tools 36.0.0**, **NDK 26.1.10909125** (Twig), **NDK 28.2.13676358** (Flutter), and **CMake 3.22.1**. Android Studio's SDK Manager can install these. Accept the Android SDK licences (`flutter doctor --android-licenses`). NDK/CMake are needed for Twig's integrated native storage libraries.
- A working internet connection for the first Flutter/Gradle dependency downloads.

Check the installation:

```sh
java -version
flutter --version
flutter doctor -v
```

The app's Android Gradle build uses the Gradle wrapper included in this ZIP. Do not install a separate Gradle version.

## 2. Extract and prepare the source

Extract `Notepad-current-app-source.zip` completely, then open a terminal in the extracted `Notepad-current-app` directory (the one containing `gradlew`, `settings.gradle.kts`, and `inklus_module/`).

Linux/macOS, or Windows with Git Bash/WSL:

```sh
bash scripts/prepare-inklus-module.sh
```

This runs `flutter pub get`, creates the local Flutter-module Android wrapper if it is missing, and checks that the selected Flutter dependencies do not include `jni` or `jni_flutter`. It can take a while on the first run. Keep the generated `inklus_module/.android/` directory in place between preparation and the Gradle build.

## 3. Build the debug APK

Linux/macOS/Git Bash/WSL:

```sh
./gradlew :app:assembleDebug
```

Windows PowerShell or Command Prompt (after running the preparation script in Git Bash/WSL):

```bat
gradlew.bat :app:assembleDebug
```

The APK will be at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

This is a **debug-signed APK**, suitable for local testing, not a production release. Install it on a USB-connected, developer-mode Android device with:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and allow installation from that file manager when Android asks. If a different signature is already installed, uninstall that copy first; uninstalling can erase its local app data.

## 4. Optional: run tests

```sh
./gradlew :app:testDebugUnitTest
```

The source ZIP includes the pinned Twig source and its upstream license/third-party notices under `third_party/twig/`; it does not contain generated build outputs, the Flutter SDK, Android SDK, Gradle caches, or signing keys. It also does not contain the shelved VM project: those files remain in the repository but are unrelated to this app build.

## Troubleshooting

- **`JAVA_HOME` is not set / Java not found:** install JDK 17, set `JAVA_HOME`, and reopen the terminal.
- **`flutter: command not found`:** add the Flutter SDK's `bin` directory to `PATH` and check that `flutter --version` reports 3.50.1.
- **Missing Android platform/build tools, NDK/CMake, or licence error:** use Android Studio SDK Manager to install Platforms 34 and 36, Build-Tools 36.0.0, NDK 26.1.10909125, NDK 28.2.13676358, and CMake 3.22.1, then accept licences.
- **Gradle says the Flutter module is not prepared:** rerun `bash scripts/prepare-inklus-module.sh` from the extracted project root.
- **Build starts but dependencies cannot download:** check internet/proxy access and rerun the Gradle command; dependency downloads are cached after a successful attempt.
- **Cannot overwrite/install the APK:** close the app first. If Android reports a signature conflict, uninstall the old build before installing this debug build.
