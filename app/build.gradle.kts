plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.carhub"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.akhilesh.carhub"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.7"
    }

    signingConfigs {
        create("carhub") {
            storeFile = file("carhub.jks")
            storePassword = "carhub123"
            keyAlias = "carhub"
            keyPassword = "carhub123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("carhub")
        }
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {

    implementation("androidx.car.app:app:1.4.0")
    implementation("androidx.car.app:app-projected:1.4.0")
    implementation("androidx.lifecycle:lifecycle-common:2.8.7")
    implementation("com.google.guava:guava:33.3.1-android")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
}
