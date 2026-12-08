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
