plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.jason.trace"
    // Android 16 (API 36), per spec / Play Store target requirement.
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jason.trace"
        minSdk = 26 // Android 8.0+, per spec
        targetSdk = 36
        versionCode = 35
        versionName = "1.0.0-rc23"
    }

    // Permanent debug signing key stored with the project so every
    // APK updates over the previous one. Without this, each build
    // environment generates a fresh debug key and Android refuses
    // the update (signature mismatch), forcing uninstall + data loss.
    val debugKeystore = rootProject.file("trace-debug.keystore")
    if (debugKeystore.exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = debugKeystore
                storePassword = "trace-debug"
                keyAlias = "trace-debug"
                keyPassword = "trace-debug"
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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
    lint {
        // Lint artifacts can't download in Muse's build VM; run lint
        // from Android Studio before Play submission instead.
        checkReleaseBuilds = false
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // Slice 6: SQLCipher (vendored AAR; see app/libs). BSD-style licence, Zetetic.
    implementation(files("libs/android-database-sqlcipher-4.5.4.aar"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
}
