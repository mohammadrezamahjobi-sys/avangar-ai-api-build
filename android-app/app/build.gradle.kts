plugins { id("com.android.application") }

android {
    buildFeatures { buildConfig = true }
    namespace = "ai.avangar.studio"
    compileSdk = 36
    defaultConfig {
        applicationId = "ai.avangar.studio"
        minSdk = 23
        targetSdk = 35
        versionCode = 24
        versionName = "0.23.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation("androidx.media3:media3-transformer:1.11.2")
    implementation("androidx.media3:media3-effect:1.11.2")
    implementation("androidx.media3:media3-common:1.11.2")
}
