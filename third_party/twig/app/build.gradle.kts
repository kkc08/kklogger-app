plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.twig.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    ndkVersion = "26.1.10909125"

    defaultConfig {
        minSdk = 24
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
        externalNativeBuild { cmake { arguments("-DANDROID_STL=none") } }
    }

    sourceSets.configureEach {
        if (name == "main") {
            java.srcDir("src/full/kotlin")
            java.srcDir("src/withNfs/kotlin")
            res.srcDir("src/withNfs/res")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures {
        viewBinding = true
        aidl = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/*.kotlin_module",
            "DebugProbesKt.bin",
            "kotlin-tooling-metadata.json",
            "META-INF/*.SF",
            "META-INF/*.DSA",
            "META-INF/*.RSA",
            "META-INF/BC*",
            "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            "META-INF/DEPENDENCIES",
            "META-INF/INDEX.LIST",
        )
        jniLibs.pickFirsts += "**/libtermux.so"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core-fs"))
    implementation(project(":fs-local"))
    implementation(project(":fs-archive-rar"))
    implementation(project(":fs-network"))
    implementation(project(":fs-smb"))
    implementation(project(":fs-nfs"))
    implementation(project(":fs-restic"))
    implementation(project(":fs-zstd"))
    implementation(project(":git-lite"))

    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.github.termux.termux-app:terminal-view:v0.118.0")
    implementation("com.github.termux.termux-app:terminal-emulator:v0.118.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.jellyfin.media3.ffmpeg)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
