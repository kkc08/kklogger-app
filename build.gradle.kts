plugins {
    id("com.android.application") version "9.3.1" apply false
    id("com.android.library") version "9.3.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.14" apply false
}

// Flutter's plugin loader normally provides this extension to native plugin
// projects. path_provider_android is explicitly linked as a host dependency,
// so supply the host's compile SDK before that plugin's build script runs.
subprojects {
    if (path == ":path_provider_android") {
        extensions.extraProperties.set(
            "flutter",
            mapOf("compileSdkVersion" to 36),
        )
    }
}
