plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.livemanager.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.livemanager.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    // Package the canonical SQL schema as app/src/main/assets/schema.sql at build time.
    sourceSets.getByName("main").assets.srcDir("../src/database")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
