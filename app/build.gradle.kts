import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp") version "2.2.20-2.0.3"
}

// Custom configuration for Tor binaries (like OnionShare)
val tor by configurations.creating

// Load signing credentials from local.properties (gitignored) or environment variables
// SECURITY: Never hardcode credentials in build files
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("local.properties")
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

fun getSigningProperty(key: String): String? {
    return keystoreProperties.getProperty(key) ?: System.getenv(key)
}

android {
    namespace = "com.securebox"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.securebox"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0-beta"

        vectorDrawables {
            useSupportLibrary = true
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // SECURITY: Credentials loaded from local.properties or environment variables
            // Required properties: KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
            val keystoreFile = getSigningProperty("KEYSTORE_FILE")
            if (keystoreFile != null) {
                storeFile = file(keystoreFile)
                storePassword = getSigningProperty("KEYSTORE_PASSWORD")
                keyAlias = getSigningProperty("KEY_ALIAS")
                keyPassword = getSigningProperty("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // Netty duplicates
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
        }
        // Required for onionwrapper to extract binaries properly
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

// Tor binaries extraction task (like OnionShare)
val torLibsDir = file("src/main/jniLibs")

tasks.register<Delete>("cleanTorBinaries") {
    delete(torLibsDir)
}

tasks.register<Copy>("unpackTorBinaries") {
    dependsOn("cleanTorBinaries")
    from(tor.map { zipTree(it) })
    into(torLibsDir)
}

tasks.named("preBuild") {
    dependsOn("unpackTorBinaries")
}

dependencies {
    // Core
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.activity:activity-compose:1.8.1")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2023.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.5")

    // Security/Crypto
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Argon2id for secure key derivation (OWASP recommended)
    implementation("com.lambdapioneer.argon2kt:argon2kt:1.6.0")

    // Room + SQLCipher for Vault (16KB Page Size Support, KSP2 compatible)
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")
    implementation("net.zetetic:sqlcipher-android:4.12.0")
    implementation("androidx.sqlite:sqlite-ktx:2.5.0")

    // QR Code
    implementation("com.google.zxing:core:3.5.2")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // CameraX for QR scanning (1.4.0+ required for 16KB page size support)
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")

    // Biometric Authentication
    implementation("androidx.biometric:biometric:1.2.0-alpha05")

    // WorkManager for scheduled backups
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Coil for image loading
    implementation("io.coil-kt:coil-compose:2.5.0")

    // EXIF handling
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Tor Integration for SecureShare (using Briar's onionwrapper like OnionShare)
    implementation("org.briarproject:onionwrapper-android:0.1.4")
    // Tor binaries - extracted via unpackTorBinaries task
    tor("org.briarproject:tor-android:0.4.8.19")
    tor("org.briarproject:lyrebird-android:0.6.2")

    // Ktor Embedded Server for SecureShare (Netty like OnionShare)
    implementation("io.ktor:ktor-server-core:2.3.7")
    implementation("io.ktor:ktor-server-netty:2.3.7")
    implementation("io.ktor:ktor-server-websockets:2.3.7")

    // OkHttp for Update Checker
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Debug
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Unit Tests (JVM)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")

    // Instrumented Tests (Android) - for crypto tests that need native libs
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test:rules:1.5.0")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
}
