plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.arka.camera.engine"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 27
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.video)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
