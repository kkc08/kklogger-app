# Build and download the APK using GitHub Actions

This project builds the Android debug APK on GitHub's hosted Linux runner. You do **not** need to install Java, Flutter, Gradle, or the Android SDK on your own computer to run this workflow. You only need access to this GitHub repository and a browser to download the result.

## Start an APK build manually

1. Open the repository: [kkc08/kklogger-app](https://github.com/kkc08/kklogger-app). Sign in with an account that has access if the repository is private.
2. Select the **Actions** tab.
3. In the left workflow list, choose **Build Android APK**.
4. Click **Run workflow**.
5. Select `main` to build the merged music UI integration.
6. Leave **Also run the JVM unit tests after the APK has been uploaded** unchecked for the simplest APK-only build. Click **Run workflow**.
7. Open the new run and wait for **Build debug APK** to finish. The workflow runs the Flutter module preparation and then assembles `:app:assembleDebug`.
8. In the run page's **Artifacts** section, download **Notepad-debug-apk**. GitHub downloads an artifact ZIP; extract it to get `app-debug.apk`.
9. APK artifacts are retained for 14 days. Download and save the APK before that period expires.

## Builds happen automatically too

A push to any branch and a pull request also start this workflow automatically. To build the latest merged app, open the run whose source is `main` and confirm its commit includes the music UI merge before downloading the artifact.

For another agent to run the build and return a verified download link, use the ready-to-copy instructions in [`docs/prompts/build-debug-apk-agent.md`](docs/prompts/build-debug-apk-agent.md).

## Optional unit tests

For a manual run, check the optional **Run the JVM unit tests** input. Tests run after the APK artifact has already been uploaded, so a test failure does not prevent downloading an APK that assembled successfully. The overall run will still be marked failed if those tests fail; check which step failed:

- **Assemble debug APK failed:** no usable APK was built. Open the run's `android-build-log` artifact or the summary's last-log-lines section to diagnose it.
- **Run optional JVM unit tests failed:** APK assembly and artifact upload completed, but one or more tests failed. The APK is still available in the same run's artifacts.
- **Build debug APK succeeded:** download `Notepad-debug-apk` even if you do not run tests.

The workflow does not currently build a signed production/release APK. The produced APK is debug-signed for installation/testing. Installing it over an app signed with a different key may require uninstalling that older copy; uninstalling can erase its local data, so back up first.

## What GitHub installs and caches

The workflow provisions JDK 17, Flutter 3.50.1 (Dart 3.14), Gradle 9.5.1, Android SDK Platform 36, Build-Tools 36.0.0, NDK 26.1.10909125 (Twig) and 28.2.13676358 (Flutter), and CMake 3.22.1. It removes the runner's preinstalled SDK platforms, build-tools, NDK/CMake versions, and emulator images, then installs only Android platforms 34/36, Build-Tools 36.0.0, and the exact native toolchain required by Twig's NFS, SMB, Zstandard, terminal, and file-operation libraries. It runs `scripts/prepare-inklus-module.sh`, which generates the local Flutter Android wrapper, resolves the Inklus module, and verifies that the JNI packages implicated in the previous embedded Draw crash are absent. GitHub Actions caches Flutter/pub and Gradle dependencies to reduce later build times. No repository secrets are needed for this debug build.

For local compilation or more details about toolchain failures, see [`BUILDING.md`](BUILDING.md) and [`BUILD-TOOLS-REPORT.md`](BUILD-TOOLS-REPORT.md).
