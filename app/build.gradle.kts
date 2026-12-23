plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.scs.baqarahalarm"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.scs.baqarahalarm"
        minSdk = 26
        targetSdk = 34
        versionCode = 15
        versionName = "2.5"
    }

    signingConfigs {
        create("release") {
            storeFile = File("/opt/data/android/baqarah-release.keystore")
            storePassword = "baqarah2026"
            keyAlias = "baqarah"
            keyPassword = "baqarah2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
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

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
