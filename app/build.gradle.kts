plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

import java.util.Properties

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.scs.baqarahalarm"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.scs.baqarahalarm"
        minSdk = 26
        targetSdk = 34
        versionCode = 36
        versionName = "2.25"
    }

    signingConfigs {
        create("release") {
            // Credentials local.properties mein hain (git-ignored) — repo mein nahi
            storeFile = File(localProps.getProperty("keystoreFile", "/opt/data/android/baqarah-release2.keystore"))
            storePassword = localProps.getProperty("keystorePass", "")
            keyAlias = localProps.getProperty("keyAlias", "baqarah")
            keyPassword = localProps.getProperty("keyPass", "")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
        }
        // Debug builds apne aap debug keystore se sign hote hain (AGP default).
        // Release key se debug sign = build bina keystore ke fail, aur debug APKs
        // production signing key se leak ho sakte hain.
        debug {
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
