plugins { id("com.android.application") }

android {
    buildFeatures { buildConfig = true }
    namespace = "ai.avangar.studio"
    compileSdk = 35
    defaultConfig {
        applicationId = "ai.avangar.studio"
        minSdk = 23
        targetSdk = 35
        versionCode = 15
        versionName = "0.14.0"
    }
}

dependencies { }
