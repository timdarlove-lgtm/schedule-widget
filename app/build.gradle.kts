plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "ru.schedule9b"
    compileSdk = 34
    defaultConfig {
        applicationId = "ru.schedule9b"
        minSdk = 26
        targetSdk = 34
        versionCode = 16
        versionName = "1.15"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.8.0")
    implementation("com.google.mediapipe:tasks-genai:0.10.27")
}
