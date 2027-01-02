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
        versionCode = 63
        versionName = "1.0.0"
    }

    // Release signing configuration reads gitignored keystore.properties.
    // Falls back to debug signing on a fresh clone without local secrets.
    signingConfigs {
        val ksProps = Properties()
        val ksFile = rootProject.file("keystore.properties")
        if (ksFile.exists()) ksFile.inputStream().use { ksProps.load(it) }
        create("release") {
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
            val relConfig = signingConfigs.getByName("release")
            signingConfig = if (relConfig.storeFile != null) relConfig else signingConfigs.getByName("debug")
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
    implementation(libs.mlkit.text.recognition)
    implementation(libs.zxing.core)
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
