# Android APK build tools and failure report

**Project:** Notepad for Android (`com.zui.notes`) with the Inklus drawing editor embedded as a Flutter module and Twig's full file manager integrated as an Android library.
**Purpose:** Explain the complete toolchain, minimum practical computer requirements, repeatable build steps, and common reasons a low-spec or generic online compiler may fail.

## Quick answer

There is no paid compiler requirement. Use the included **Gradle wrapper** with **JDK 17**, **Flutter 3.50.1 stable (Dart 3.14)**, **Android SDK Platforms 34 and 36**, **Android Build-Tools 36.0.0**, **NDK 26.1.10909125** (Twig), **NDK 28.2.13676358** (Flutter), and **CMake 3.22.1**. Prepare the embedded Flutter module first with the included script, then run the wrapper task to build the debug APK. Twig's native NFS, SMB, Zstandard, terminal, and file-operation components use the pinned NDK/CMake pair.

A low-cost computer can compile this project, but a 4 GB RAM machine, very little free storage, unstable internet, or an online compiler that cannot install Android SDK components is likely to run out of memory, stall on dependency downloads, or fail before compilation. Recommended practical baseline: **64-bit Windows/macOS/Linux, 4 CPU cores, 16 GB RAM, and at least 35 GB free disk space**. Eight GB RAM can work if other apps are closed and Gradle stays at its configured 4 GB heap, but is less reliable. These are practical recommendations, not official Android minimums.

## Required tools and pinned versions

| Tool | Required version / setting | Why it is needed |
| --- | --- | --- |
| Operating system | 64-bit Windows 10/11, macOS, or Linux | Runs the Android Gradle build and Flutter toolchain. For Windows, run the Flutter preparation script using Git Bash or WSL. |
| Java Development Kit | **JDK 17**; `JAVA_HOME` must point to it | Runs Gradle and compiles Java/Kotlin bytecode targeted at JVM 17. A newer or older JDK is not a substitute for the pinned JDK without validating compatibility. |
| Flutter SDK | **Flutter 3.50.1 stable**, with its bundled **Dart 3.14** SDK | Resolves and prepares the embedded Inklus Flutter module and its Android project. Keep Flutter on `PATH`. |
| Android SDK Platforms | **API 34 and API 36** | The host app uses `compileSdk = 36`; Twig's native filesystem libraries use `compileSdk = 34`. The app's minimum install API is 24 (Android 7.0) and target API is 35. |
| Android SDK Build-Tools | **36.0.0** | Required by the configured Android build workflow. |
| Android NDK | **26.1.10909125** and **28.2.13676358** | Twig uses NDK 26.1 for native helpers; Flutter's generated Android module requires NDK 28.2. Both must be installed side-by-side. |
| CMake | **3.22.1** | Configures Twig's native Android libraries. |
| Android SDK command-line tools | Recent command-line tools / SDK Manager | Needed to install Platform 36, Build-Tools 36.0.0, and accept SDK licences. Android Studio includes these tools. |
| Gradle | Use the included wrapper: **Gradle 9.5.1** | `gradlew` / `gradlew.bat` downloads and runs the pinned distribution automatically. Do not substitute a system Gradle installation. |
| Android Gradle Plugin | **9.3.1**, configured in the project | Gradle plugin that builds the Android application and Flutter module. It is resolved automatically by Gradle. |
| Kotlin Compose plugin | **2.4.21** | Compiles the app's Kotlin and Jetpack Compose UI. Gradle resolves it from the configured plugin repositories. |
| Python 3 (optional) | Python 3 available in `PATH` | Only needed if regenerating the source ZIP with `scripts/package-source-zip.sh`; **not needed to compile the APK**. |
| Git Bash or WSL (Windows only) | Current Git for Windows or WSL | Runs the module preparation shell script. After preparation, the actual APK build can run from PowerShell using `gradlew.bat`. |

**Android Studio is optional.** It is a convenient free way to install the Android SDK and inspect the project, but the APK can be built from a terminal. No paid IDE, cloud compiler account, release keystore, Firebase project, or private token is needed for a local debug APK.

## Internet access and disk space

The first build needs an internet connection. Flutter and Gradle download dependencies and the Android module wrapper from their configured repositories. A firewall, proxy, captive portal, DNS issue, or restricted hosted compiler can cause dependency-resolution failures even when the source code is valid. After a complete successful download, many dependencies are cached, but a clean environment still needs network access.

Allow downloads from the Flutter/Dart package repository and the Google/Maven/Gradle repositories used by the project, including Google Maven, Maven Central, Gradle Plugin Portal, Flutter's Android Maven repository, Flutter's package source, and JitPack for Twig's terminal artifacts. The Gradle wrapper itself also downloads Gradle 9.5.1.

Plan for **35 GB or more free space** on a small/clean build machine. Space is used by the Flutter SDK, Android SDK and NDK/CMake toolchains, Gradle distribution and caches, pub cache, native build outputs, temporary build data, and final APK. Low disk space can present as a Gradle, Kotlin, Flutter, or ZIP write error.

## Repeatable source-ZIP build steps

1. Extract `Notepad-current-app-source.zip` completely. Open a terminal in the extracted `Notepad-current-app` project root (the directory containing `gradlew`, `settings.gradle.kts`, `app/`, and `inklus_module/`). Do not try to compile from inside the ZIP viewer.
2. Install JDK 17, Flutter 3.50.1 stable, Android SDK Platforms 34 and 36, Android Build-Tools 36.0.0, NDK 26.1.10909125, NDK 28.2.13676358, and CMake 3.22.1. Accept Android licences:

   ```sh
   flutter doctor --android-licenses
   flutter doctor -v
   java -version
   flutter --version
   ```

   Check that Java reports version 17 and Flutter reports 3.50.1.
3. Prepare the embedded Flutter module. This source ZIP intentionally omits generated Flutter wrapper/cache directories; the preparation script creates them and checks for unwanted JNI-dependent plugin packages:

   ```sh
   bash scripts/prepare-inklus-module.sh
   ```

   On Windows use Git Bash or WSL for this step. Do not delete `inklus_module/.android/` between this preparation and the Gradle build.
4. Build the debug APK from the project root:

   ```sh
   ./gradlew :app:assembleDebug
   ```

   On Windows, use `gradlew.bat :app:assembleDebug` from PowerShell or Command Prompt after the preparation step.
5. The output is:

   ```text
   app/build/outputs/apk/debug/app-debug.apk
   ```

   It is debug-signed and intended for personal testing. A debug build is not a Play Store release. To install over the same signing key's existing build with Android Platform Tools installed:

   ```sh
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   If Android reports a signature mismatch, the existing app was signed with a different key. Uninstalling the old app may erase its local data, so back up anything important first.

6. Optional: run JVM unit tests separately:

   ```sh
   ./gradlew :app:testDebugUnitTest
   ```

   A failing unit-test task does not necessarily mean the APK assembly task failed. Read the task name and its report separately from `:app:assembleDebug`.

## Low-cost and hosted compiler caveats

- **Very low RAM:** Gradle is configured with a 4 GB JVM heap. With only 4 GB total system memory, Android Studio, a browser, antivirus, and Gradle compete for memory; the OS may kill the daemon or the build may report an out-of-memory error. Close other programs and use terminal-only builds. If possible use 8 GB minimum and 16 GB recommended; avoid reducing the configured Gradle heap unless you are prepared for slower or failed builds.
- **Slow CPU:** the first build compiles Kotlin, Compose, Android resources, and Flutter artifacts. A two-core budget laptop may eventually build, but the first build can take considerably longer. Keep the computer powered and prevent sleep during dependency downloads/build.
- **Small disk:** clean CI runners or low-capacity laptops can run out of space while installing the SDK and caches. Free disk space before retrying; deleting the generated `.android` wrapper before compilation means you must run the preparation script again.
- **Generic online compilers:** many browser compilers only support plain Java/Kotlin or a standard Gradle project. This app needs Flutter SDK 3.50.1, the Flutter module preparation step, Android SDK APIs 34 and 36, Build-Tools 36.0.0, NDKs 26.1.10909125 and 28.2.13676358, CMake 3.22.1, JDK 17, Gradle 9.5.1, and outbound access to multiple dependency repositories. A service without all of those capabilities will fail regardless of whether the source is correct. Some hosted builders also have RAM, disk, timeout, or download quotas.
- **Phone-only compilation:** this ZIP is intended for a desktop/laptop or a hosted Android builder with the complete toolchain. It is not designed to be compiled by tapping the ZIP on an Android phone.
- **Wrong Java/Flutter versions:** old system Java, another Flutter version earlier on `PATH`, or a mismatched Dart SDK can break Gradle startup, Kotlin/Compose compilation, or package resolution. Check `java -version`, `flutter --version`, and `where java` (Windows) / `which java` (macOS/Linux) when versions look wrong.
- **Unprepared Flutter module:** Gradle deliberately fails if `inklus_module/.android/include_flutter.groovy` is missing. Run the preparation script before Gradle.
- **JNI package drift:** the module pins compatible Android storage plugin versions and the preparation script checks the resolved package graph. If a developer removes those overrides or upgrades packages, `jni`/`jni_flutter` may reappear and can cause `libdartjni.so` loading problems in the embedded Flutter engine at runtime.
- **SDK licences or missing SDK packages:** install Android Platforms 34 and 36, Build-Tools 36.0.0, NDK 26.1.10909125, NDK 28.2.13676358, and CMake 3.22.1 with Android Studio SDK Manager or `sdkmanager`, then accept licences. `compileSdk` missing and license errors are environment setup issues, not Kotlin source errors.
- **Download/proxy failure:** retry with stable internet, check proxy/firewall configuration, and do not use offline mode on the first build. Gradle's wrapper distribution and pub dependencies must be downloaded before the offline cache is usable.
- **Filesystem/extraction issues:** extract to a normal local folder with write access and a short path. Do not build from inside a compressed-archive viewer, read-only folder, network share with flaky locking, or a path whose permissions block Gradle from writing `.gradle`, `build/`, or the Flutter module output.

## Known verification status and how to interpret it

The latest Android workflow associated with commit `3a5fcef` successfully completed **Assemble debug APK** and uploaded the debug APK artifact. The subsequent, separate **Run unit tests** step failed, so GitHub marks the overall workflow as failed even though APK assembly passed. See [the workflow run](https://github.com/kkc08/kklogger-app/actions/runs/46759707107).

This CI result proves that the configured toolchain can assemble the APK in its runner; it does not prove that every unit test passes, nor does a successful compile alone prove runtime behavior on a physical Android device. The most useful first diagnostic is the **first failed Gradle task**: distinguish `:app:assembleDebug` from `:app:testDebugUnitTest`, then inspect `build.log`/the uploaded `android-build-log` artifact for the actual error.

## Source ZIP regeneration

If Python 3 and Bash are installed, regenerate the source archive from the project root with:

```sh
bash scripts/package-source-zip.sh
```

This packaging step is separate from compilation. It excludes generated Flutter wrappers, caches, build output, and APKs; the person building the ZIP must still run the preparation command above.
