plugins {
    id("com.android.library") version "8.7.3" apply false
    id("com.google.dagger.hilt.android") version "2.53.1" apply false
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}

// Hilt/KSP multi-round workaround used by the upstream VM.
subprojects { afterEvaluate { tasks.withType<JavaCompile>().configureEach { exclude("**/byRounds/**") } } }

// Offline verification bundle for Android Studio / the local Gradle wrapper.
// Device tests are separate: they must only run on a disposable emulator.
tasks.register("verifyLocalBuild") {
    group = "verification"
    description = "Build the debug app and test fixtures and run app/VM JVM tests"
    dependsOn(":app:assembleDebug", ":app:assembleDebugAndroidTest", ":vm-smoke-guest:bundleDebug")
    dependsOn(":app:testDebugUnitTest", ":core:virtualization:testDebugUnitTest")
}
