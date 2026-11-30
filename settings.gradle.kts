pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "Notepad"
include(":app")

include(":core:virtualization")
include(":core:model")
include(":core:hook")
include(":core:binder")
include(":core:apk")
include(":core:sandbox")
include(":core:designsystem")
include(":core:common")
include(":core:framework")
include(":core:services")
include(":feature:launcher")
include(":feature:appmanager")
include(":feature:settings")
include(":feature:filemanager")

include(":vm-smoke-guest")
