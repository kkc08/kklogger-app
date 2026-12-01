pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        maven("https://storage.googleapis.com/download.flutter.io")
    }
}
rootProject.name = "Notepad"
include(":app")

val inklusFlutterInclude = file("inklus_module/.android/include_flutter.groovy")
if (!inklusFlutterInclude.isFile) {
    throw GradleException("Inklus Flutter module is not prepared. Run: bash scripts/prepare-inklus-module.sh")
}
apply(from = inklusFlutterInclude)
