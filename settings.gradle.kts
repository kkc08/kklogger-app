pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        maven("https://storage.googleapis.com/download.flutter.io")
        maven("https://jitpack.io") // Twig's terminal-view and terminal-emulator artifacts
    }
}
rootProject.name = "Notepad"
include(":app", ":twig-ui", ":core-fs", ":fs-local", ":fs-archive", ":fs-archive-rar", ":fs-network", ":fs-smb", ":fs-restic", ":fs-zstd", ":fs-nfs", ":git-lite")

project(":twig-ui").projectDir = file("third_party/twig/app")
project(":core-fs").projectDir = file("third_party/twig/core-fs")
project(":fs-local").projectDir = file("third_party/twig/fs-local")
project(":fs-archive").projectDir = file("third_party/twig/fs-archive")
project(":fs-archive-rar").projectDir = file("third_party/twig/fs-archive-rar")
project(":fs-network").projectDir = file("third_party/twig/fs-network")
project(":fs-smb").projectDir = file("third_party/twig/fs-smb")
project(":fs-restic").projectDir = file("third_party/twig/fs-restic")
project(":fs-zstd").projectDir = file("third_party/twig/fs-zstd")
project(":fs-nfs").projectDir = file("third_party/twig/fs-nfs")
project(":git-lite").projectDir = file("third_party/twig/git-lite")

val inklusFlutterInclude = file("inklus_module/.android/include_flutter.groovy")
if (!inklusFlutterInclude.isFile) {
    throw GradleException("Inklus Flutter module is not prepared. Run: bash scripts/prepare-inklus-module.sh")
}
apply(from = inklusFlutterInclude)

// Flutter add-to-app does not always expose every generated plugin project to
// the host app. The embedded Dart bundle still calls path_provider's Pigeon
// API, so make its Android implementation an explicit host dependency.
val flutterPluginMetadata = file("inklus_module/.flutter-plugins-dependencies")
if (flutterPluginMetadata.isFile) {
    @Suppress("UNCHECKED_CAST")
    val pluginMetadata = groovy.json.JsonSlurper().parseText(
        flutterPluginMetadata.readText(),
    ) as? Map<String, Any?>
    @Suppress("UNCHECKED_CAST")
    val androidPlugins = (pluginMetadata?.get("plugins") as? Map<String, Any?>)
        ?.get("android") as? List<Map<String, Any?>>
    val pathProvider = androidPlugins?.firstOrNull {
        it["name"] == "path_provider_android"
    }
    val pluginPath = pathProvider?.get("path") as? String
    if (!pluginPath.isNullOrBlank()) {
        if (findProject(":path_provider_android") == null) {
            include(":path_provider_android")
            project(":path_provider_android").projectDir =
                file("$pluginPath/android")
        }
    } else {
        throw GradleException(
            "path_provider_android was not resolved by Flutter. Run flutter pub get in inklus_module.",
        )
    }
} else {
    throw GradleException(
        "Flutter plugin metadata is missing. Run scripts/prepare-inklus-module.sh before Gradle configuration.",
    )
}
