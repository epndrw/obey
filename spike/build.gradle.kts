// THROWAWAY SPIKE MODULE.
// Proves UsageStatsManager + TYPE_APPLICATION_OVERLAY work on a real device.
// Delete this whole directory and the include(":spike") line in settings.gradle.kts
// once the findings are folded into :app.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.obey.spike"
    // See :app -- current AndroidX requires 37. targetSdk stays 36.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.obey.spike"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
