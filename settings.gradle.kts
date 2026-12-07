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
// API, so make its Android implementation an explicit host dependency. Resolve
// the package from pub's package_config (the stable output of `flutter pub get`)
// rather than relying on the optional legacy .flutter-plugins file.
val pubPackageConfig = file("inklus_module/.dart_tool/package_config.json")
if (!pubPackageConfig.isFile) {
    throw GradleException(
        "Flutter package metadata is missing. Run scripts/prepare-inklus-module.sh before Gradle configuration.",
    )
}
@Suppress("UNCHECKED_CAST")
val packageConfig = groovy.json.JsonSlurper().parseText(
    pubPackageConfig.readText(),
) as? Map<String, Any?>
@Suppress("UNCHECKED_CAST")
val packages = packageConfig?.get("packages") as? List<Map<String, Any?>>
val pathProviderPackage = packages?.firstOrNull {
    it["name"] == "path_provider_android"
}
val pathProviderRoot = pathProviderPackage?.get("rootUri") as? String
if (pathProviderRoot.isNullOrBlank()) {
    throw GradleException(
        "path_provider_android was not resolved by Flutter. Check inklus_module/pubspec.yaml and run flutter pub get.",
    )
}
val pathProviderAndroidProject = file(
    pubPackageConfig.toURI().resolve(pathProviderRoot),
).resolve("android")
if (!pathProviderAndroidProject.isDirectory) {
    throw GradleException(
        "path_provider_android Android project was not found at $pathProviderAndroidProject.",
    )
}
if (findProject(":path_provider_android") == null) {
    include(":path_provider_android")
    project(":path_provider_android").projectDir = pathProviderAndroidProject
}
// This plugin normally receives Flutter's Android SDK extension from Flutter's
// plugin loader. Since the module plugin is added explicitly to the host graph,
// provide the same compile SDK value before its build script is evaluated.
gradle.beforeProject { candidate ->
    if (candidate.path == ":path_provider_android") {
        candidate.extensions.extraProperties.set(
            "flutter",
            mapOf("compileSdkVersion" to 36),
        )
    }
}
