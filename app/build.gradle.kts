plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.itus.bountyjoin"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.itus.bountyjoin"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        // OpenCV ships one native library per CPU type; phones use these two. Add "x86_64" to
        // test on an emulator.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Debug key, so you can build a release APK right away. Make your own key when you publish.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("org.opencv:opencv:4.10.0")
}
