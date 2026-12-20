// A YouTube-kinyero (NewPipeExtractor) verzioja
val extractorVersion = "v0.27.2"

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "hu.ompolytecso.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "hu.ompolytecso.tecso3"
        minSdk = 29
        targetSdk = 35
        // A GitHub-futas sorszama: minden forditas nagyobb verziokodot kap,
        // igy az uj APK a regi fole telepitheto
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "0.1.$run"

        buildConfigField("String", "EXTRACTOR_VERSION", "\"$extractorVersion\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    // LAME MP3-kodolo (C, NDK)
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Allando alairokulcs (GitHub Secretbol); nelkule a release nincs alairva
    val ksFile = System.getenv("RELEASE_KEYSTORE_FILE")
    signingConfigs {
        if (ksFile != null) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ksFile != null) signingConfig = signingConfigs.getByName("release")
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
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf("META-INF/*.md", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

dependencies {
    // YouTube-kinyero (GPLv3)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:$extractorVersion")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Lejatszas
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // Letoltes utan: lejatszhato M4A es a kulon kep+hang osszefuzese MP4-be
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-muxer:$media3")

    // Letoltes
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Felulet
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")
}
