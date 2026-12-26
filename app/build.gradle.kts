import java.util.Properties

plugins {
    // AGP 9 has Kotlin support built in, so no separate kotlin-android plugin is needed.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Secrets (ARCore API key) are read from local.properties, which is git-ignored.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.parkar.app"
    // Android 17 (API 37.2): required by the current AndroidX/Compose libraries.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.parkar.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        // Used from week 2 by the ARCore Geospatial API (AndroidManifest meta-data).
        val arcoreApiKey = localProps.getProperty("ARCORE_API_KEY", "").trim()
        manifestPlaceholders["arcoreApiKey"] = arcoreApiKey
        // Lets the app know whether the Geospatial API can be used (never exposes the key itself).
        buildConfigField("boolean", "HAS_ARCORE_API_KEY", arcoreApiKey.isNotEmpty().toString())
    }

    buildTypes {
        debug {
            // Phones + the x86_64 emulator.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        // Release = the build to test on a phone and to demo: much faster than debug
        // (no debugger hooks, fully optimised Compose). Signed with the local debug key so it
        // installs like the debug APK; use a real keystore before publishing on the Play Store.
        release {
            signingConfig = signingConfigs.getByName("debug")
            // Native libraries (Filament, MediaPipe, ARCore) for 64-bit ARM phones only: every current
            // ARCore phone is arm64. To run the release build on the emulator: -PemulatorAbi
            ndk { abiFilters += if (project.hasProperty("emulatorAbi")) "x86_64" else "arm64-v8a" }
            // R8 removes the library code and resources the app never uses.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    // MediaPipe memory-maps the .tflite model: it must not be compressed in the APK.
    androidResources {
        noCompress += "tflite"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.location)

    // AR: ARCore + SceneView (Filament renderer, Compose API)
    implementation(libs.arcore)
    implementation(libs.sceneview.ar)

    // AI: MediaPipe object detection + ML Kit OCR
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.mlkit.text.recognition)
}
