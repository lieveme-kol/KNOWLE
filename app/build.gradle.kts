plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val stableStoreFile = System.getenv("KNOWLE_KEYSTORE_FILE")
val stableStorePassword = System.getenv("KNOWLE_KEYSTORE_PASSWORD")
val stableKeyAlias = System.getenv("KNOWLE_KEY_ALIAS")
val stableKeyPassword = System.getenv("KNOWLE_KEY_PASSWORD")
val hasStableSigning = !stableStoreFile.isNullOrBlank() &&
    !stableStorePassword.isNullOrBlank() &&
    !stableKeyAlias.isNullOrBlank() &&
    !stableKeyPassword.isNullOrBlank()

android {
    namespace = "com.knowle.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.knowle.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 115
        versionName = "0.1.0"
    }

    signingConfigs {
        if (hasStableSigning) {
            create("stable") {
                storeFile = file(stableStoreFile!!)
                storeType = "PKCS12"
                storePassword = stableStorePassword
                keyAlias = stableKeyAlias
                keyPassword = stableKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasStableSigning) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(libs.androidx.room.runtime)
    implementation(project(":feature:library"))
    implementation(project(":feature:import"))
    implementation(project(":feature:review"))
    implementation(project(":feature:plan"))
    implementation(project(":feature:progress"))
    implementation(project(":feature:reader"))
    implementation(project(":feature:course"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
