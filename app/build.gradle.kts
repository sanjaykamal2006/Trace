import java.util.Properties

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
        versionCode = 62
        versionName = "1.0.0-rc50"
    }

    // Permanent debug signing key stored with the project so every
    // APK updates over the previous one. Without this, each build
    // environment generates a fresh debug key and Android refuses
    // the update (signature mismatch), forcing uninstall + data loss.
    signingConfigs {
        // Signing identity lives in gitignored keystore.properties
        // (never tracked). Same keystore/alias/password as before,
        // so APKs still update in place on Jason's phone. A fresh
        // clone without the file falls back to the standard debug
        // key and still builds.
        val ksProps = Properties()
        val ksFile = rootProject.file("keystore.properties")
        if (ksFile.exists()) ksFile.inputStream().use { ksProps.load(it) }
        getByName("debug") {
            val store = ksProps.getProperty("storeFile")
            if (store != null && rootProject.file(store).exists()) {
                storeFile = rootProject.file(store)
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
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
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.pdfbox.android)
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
