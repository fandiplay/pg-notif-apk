plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.fandiplay.pgnotif"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.fandiplay.pgnotif"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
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
}

// No external dependencies on purpose: pure Android framework, so the build
// stays small and there is nothing to break when a library changes.
dependencies {
}
