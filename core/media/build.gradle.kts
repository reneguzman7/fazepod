plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.android)
}

android {
    namespace = "dev.fazepod.media"
    compileSdk = 36
    defaultConfig {
        minSdk = 31
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core:model"))
    testImplementation(libs.junit)
}
