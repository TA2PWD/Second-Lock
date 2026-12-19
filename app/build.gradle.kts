plugins {
    id("com.android.application")
}

android {
    namespace = "com.ta2pwd.secondlock"
    compileSdk = 37

    defaultConfig {
        // Change this in your own version so both apps can be installed side by side.
        applicationId = "com.ta2pwd.secondlock"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
