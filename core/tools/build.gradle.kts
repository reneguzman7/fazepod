plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.android)
}

android {
    namespace = "dev.fazepod.tools"
    compileSdk = 36
    defaultConfig {
        minSdk = 31
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true } // android.util.Log
}

dependencies {
    api(project(":core:model"))
    api(libs.coroutines)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
