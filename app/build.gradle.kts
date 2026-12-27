import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("kotlin-parcelize")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}

android {
    namespace = "com.kyronix.swadhyaa"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kyronix.swadhyaa"
        minSdk = 24
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1).coerceAtLeast(1)
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        buildConfigField("String", "GITHUB_REPO",
            "\"${System.getenv("GITHUB_REPOSITORY") ?: ""}\""
        )
        val googleWebClientId = (
            localProps.getProperty("GOOGLE_WEB_CLIENT_ID")
                ?: System.getenv("GOOGLE_WEB_CLIENT_ID")
                ?: ""
            ).replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        val devKsPath = System.getenv("DEV_KEYSTORE_PATH")
        if (!devKsPath.isNullOrBlank()) {
            create("devPersistent") {
                storeFile = file(devKsPath)
                storePassword = System.getenv("DEV_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DEV_KEY_ALIAS")
                keyPassword = System.getenv("DEV_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
        val ksPath = System.getenv("PROD_KEYSTORE_PATH")
        if (!ksPath.isNullOrBlank()) {
            create("prod") {
                storeFile = file(ksPath)
                storePassword = System.getenv("PROD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PROD_KEY_ALIAS")
                keyPassword = System.getenv("PROD_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            signingConfigs.findByName("devPersistent")?.let { signingConfig = it }
        }
        create("prod") {
            dimension = "env"
            signingConfigs.findByName("prod")?.let { signingConfig = it }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    sourceSets {
        getByName("main") {
            kotlin.srcDir(layout.buildDirectory.dir("generated/uniffi/main/kotlin"))
        }
    }
    packaging {
        jniLibs {
            // Extracts native .so libs on install so Android 15/16 16KB page-size
            // devices never reject uncompressed 4KB-aligned native libraries.
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/INDEX.LIST",
                "META-INF/ASL2.0",
                "META-INF/LGPL2.1",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE.md",
                "META-INF/*.kotlin_module"
            )
        }
    }
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
    buildFeatures {
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("androidx.sqlite:sqlite:2.4.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    // MediaSession + MediaStyle notification support
    implementation("androidx.media:media:1.7.0")

    implementation("androidx.work:work-runtime-ktx:2.9.0")
    // WebViewAssetLoader: serves assets/agent/* on an https origin (Puter.js sign-in needs a real origin)
    implementation("androidx.webkit:webkit:1.11.0")

    // UniFFI Kotlin runtime (JNA AAR for Android, JAR on JVM unit-test classpath)
    implementation("net.java.dev.jna:jna:5.14.0@aar")
    testImplementation("net.java.dev.jna:jna:5.14.0")

    // Google Sign-In (Credential Manager) + Google Drive appDataFolder authorization
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("com.google.apis:google-api-services-drive:v3-rev20240914-2.0.0")

    // Dockyard Reader Engine is Rust-first (rust/dockyard_reader_core via UniFFI/JNA).
    // Legacy PDFBox/ML Kit/BouncyCastle/ZXing/Tesseract/LibreDWG authoring & OCR deps removed.

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    testImplementation("org.json:json:20240303")
}
