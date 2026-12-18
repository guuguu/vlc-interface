plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersionName = (findProperty("appVersionName") as String?) ?: "0.2.0"
val appVersionCode = ((findProperty("appVersionCode") as String?) ?: "1").toInt()

android {
    namespace = "app.prj007"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.prj007"   // its own application id
        minSdk = 29          // Android 10 and newer (2026-11-28: Huawei / EMUI 12 = Android 10)
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    // Native audio output (AAudio) for balance, preamp and stereo VU levels.
    ndkVersion = "27.2.12479018"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        create("test") {
            // Test key committed for personal test builds only. Replace before any public release.
            storeFile = rootProject.file("keystore/prj007-release.jks")
            storePassword = "prj007-test"
            keyAlias = "prj007"
            keyPassword = "prj007-test"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("test")
        }
        debug {
            signingConfig = signingConfigs.getByName("test")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
        )
    }

    buildFeatures { compose = true }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/INDEX.LIST", "META-INF/versions/*/module-info.class", "module-info.class", "META-INF/versions/*/OSGI-INF/MANIFEST.MF"
            )
        }
        jniLibs {
            useLegacyPackaging = false
            // libprojectM (prebuilt): packaged once even if both CMake and the jniLibs folder bring it.
            pickFirsts += "**/libprojectM-4.so"
        }
    }

    // Prebuilt libprojectM (built by the "Build libprojectM" workflow) is packaged into the APK from here.
    sourceSets { getByName("main") { jniLibs.srcDirs("src/main/cpp/projectm/lib") } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // engine007 (prj007's own engine) on Android Media3: music (step 1), radio (step 2), videos (step 3, 2026-12-10 —
    // libVLC removed); FFmpeg inside it (app/src/main/cpp/ffmpeg) for what Android can't decode.
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")   // radio: HLS stations (step 2)
    implementation("androidx.media3:media3-extractor:1.5.1")       // ICY / ID3 metadata classes
    implementation("androidx.media3:media3-datasource:1.5.1")
    implementation("androidx.media3:media3-decoder:1.5.1")        // FFmpeg sound / picture renderers (player/ff)
    // FTP / FTPS listing (2026-12-10, was libVLC's browser).
    implementation("commons-net:commons-net:3.11.1")
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")
    // SFTP: the app's own client (modern SSH algorithms; BouncyCastle for Ed25519 / Curve25519 on Android).
    implementation("com.github.mwiede:jsch:0.2.21")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Writing ReplayGain tags (ID3v2, Vorbis comments, MP4) into music files.
    implementation("net.jthink:jaudiotagger:3.0.1")
    // Word recognition for the subtitle auto sync (request 367): Vosk, offline (Apache 2.0); its speech models are
    // downloaded by the app when a language is chosen. As AARs only (JNA's jar would clash with its AAR).
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
}
