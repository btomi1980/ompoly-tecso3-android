// A YouTube-kinyero (NewPipeExtractor) verzioja
val extractorVersion = "v0.27.3"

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
            // Telefonok es tabletek; az x86_64 (emulator) kimarad, mert a yt-dlp Pythonja ABI-nkent ~15 MB
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Kepernyo-galeria (Roborazzi + Robolectric): a felulet kepei telefon nelkul
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("roborazzi.test.record", "true")
                it.maxHeapSize = "2g"
            }
        }
    }
    packaging {
        // A yt-dlp Pythonja (libpython.zip.so) csak kicsomagolt nativ konyvtarkent indul
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += setOf("META-INF/*.md", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

dependencies {
    // YouTube-kinyero (GPLv3)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:$extractorVersion")
    // yt-dlp tartalek-motor (Python + yt-dlp + QuickJS); a yt-dlp szkript futas kozben frissul
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    // A yt-dlp JSON-valaszanak beolvasasa (a konyvtar maga is ezt hasznalja)
    implementation("com.fasterxml.jackson.core:jackson-databind:2.11.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Lejatszas
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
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

    // Kepernyo-galeria es kiferes-ellenorzes (lasd app/src/test, .github/workflows)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// A kepernyo-galeria hibauzenetei (pl. melyik felirat nem fer ki) a forditasi naploban is latszanak
tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = false
    }
}

// Kotlin 2.5 (a YouTube-motor, NewPipeExtractor is ezzel keszul; a regi kotlinOptions megszunt)
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
