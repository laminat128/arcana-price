plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.arcanaprice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.arcanaprice"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    buildToolsVersion = "34.0.0"

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("ARCANA_KEYSTORE") ?: "arcana-price.jks")
            storePassword = System.getenv("ARCANA_STORE_PASS") ?: "arcana2026"
            keyAlias = System.getenv("ARCANA_KEY_ALIAS") ?: "arcana"
            keyPassword = System.getenv("ARCANA_KEY_PASS") ?: "arcana2026"
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        getByName("release") {
            isMinifyEnabled = false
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
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.brotli:dec:0.1.2")
}
