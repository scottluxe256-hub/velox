plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

android {
    namespace = "com.scott.velox"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.scott.velox"
        minSdk = 29 // Android 10
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Kunci ABI ke arm64-v8a biar library LibVLC nggak ikut bengkak
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Arahkan Gradle ke struktur folder flat
    sourceSets {
        getByName("main") {
            manifest.srcFile("kotlin/AndroidManifest.xml")
            java.setSrcDirs(listOf("kotlin"))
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
            // Sementara false dulu sampai proguard-rules.pro disiapin buat LibVLC & JNI
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Wajib true: kompres file .so di dalam APK + pastikan libffmpeg.so
            // diekstrak ke nativeLibraryDir biar bisa dijalankan Rust
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    // Pemutar preview semua codec (AV1, H.265, Opus, xHE-AAC)
    implementation("org.videolan.android:libvlc-all:3.6.0")
}
