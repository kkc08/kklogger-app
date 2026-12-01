plugins {
    id("com.android.library") version "8.7.3" apply false
    id("com.google.dagger.hilt.android") version "2.53.1" apply false
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}

// Work around Hilt/KSP multi-round Java source generation in the embedded VM modules.
subprojects {
    afterEvaluate {
        tasks.withType<JavaCompile>().configureEach {
            exclude("**/byRounds/**")
        }
    }
}
