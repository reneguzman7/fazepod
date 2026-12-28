plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.android)
}

android {
    namespace = "dev.fazepod.bluetooth"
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
    implementation(project(":core:media"))
    api(project(":core:model"))
    api(project(":core:protocol"))
    api(libs.coroutines)
    implementation(libs.hiddenapi)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
