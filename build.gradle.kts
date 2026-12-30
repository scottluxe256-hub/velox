import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application") version "9.5.3"
    // org.jetbrains.kotlin.android dihapus — Kotlin sudah built-in di AGP 9.x
    // Jika AGP 9.5 mengalami kendala kompatibilitas dengan Kotlin 2.5.0,
    // turunkan versi ini ke "2.4.21" atau "2.2.10" (default AGP 9.5).
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
}

android {
    namespace = "com.scott.aeroshi"
    ndkVersion = "27.2.12479018"

    // Compose BOM 2026.11.01 wajib compileSdk 37.1
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.scott.aeroshi"
        minSdk = 29 // Android 10
        targetSdk = 37 // Android 17
        versionCode = 1
        versionName = "1.0.0"

        // Kunci ABI ke arm64-v8a agar libffmpeg.so, libdav1d.so, dan libcore.so tetap ramping
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Arahkan Gradle ke struktur folder flat
    sourceSets {
        getByName("main") {
            manifest.srcFile("kotlin/AndroidManifest.xml")
            java.setSrcDirs(listOf("kotlin"))
            kotlin.setSrcDirs(listOf("kotlin"))
            res.setSrcDirs(listOf("kotlin/res"))
            jniLibs.setSrcDirs(listOf("jniLibs"))
        }
    }

    // Ambil keystore dari env var GitHub Actions
    signingConfigs {
        val keystorePath = System.getenv("KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Wajib true: kompres file .so + pastikan libffmpeg.so diekstrak ke
            // nativeLibraryDir agar bisa dijalankan langsung oleh Rust
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.activity:activity-compose:1.13.1")

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")

    val media3Version = "1.5.0"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-decoder:$media3Version")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))
    implementation("com.composables:icons-lucide-cmp:2.2.1")

    implementation("io.github.kyant0:shapes:1.0.2")

    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("com.github.bumptech.glide:compose:1.0.0-beta01")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")

    implementation("org.aomedia.avif.android:avif:1.1.1.14d8e3c4")
}
