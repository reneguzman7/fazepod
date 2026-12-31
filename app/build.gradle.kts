plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
}

// docs/RELEASE_SIGNING.md explains the four variables. Without them the release stays unsigned.
val signingVariables = listOf(
    "FAZEPOD_KEYSTORE_PATH", "FAZEPOD_KEYSTORE_PASSWORD", "FAZEPOD_KEY_ALIAS", "FAZEPOD_KEY_PASSWORD",
)
// GitHub passes an undefined secret as an empty text.
val signingValues = signingVariables.associateWith { providers.environmentVariable(it).orNull.orEmpty() }
    .filterValues { it.isNotBlank() }
val missingVariables = signingVariables - signingValues.keys
if (signingValues.isNotEmpty() && missingVariables.isNotEmpty()) {
    throw GradleException("Release signing is incomplete. Missing: ${missingVariables.joinToString()}")
}
val uploadKeystore = signingValues["FAZEPOD_KEYSTORE_PATH"]?.let { file(it) }
if (uploadKeystore?.isFile == false) logger.warn("The release stays unsigned. FAZEPOD_KEYSTORE_PATH is not a file.")

android {
    namespace = "dev.fazepod.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.fazepod.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 7
        versionName = "0.7"
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    signingConfigs {
        if (uploadKeystore?.isFile == true) {
            create("release") {
                storeFile = uploadKeystore
                storePassword = signingValues.getValue("FAZEPOD_KEYSTORE_PASSWORD")
                keyAlias = signingValues.getValue("FAZEPOD_KEY_ALIAS")
                keyPassword = signingValues.getValue("FAZEPOD_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true } // android.util.Log
    buildFeatures { compose = true }
    // The same languages as res/xml/locales_config.xml. Libraries bring about eighty more.
    androidResources { localeFilters += listOf("en", "es", "de", "pt-rBR", "zh-rCN", "fr", "it") }
    // Only the coroutines debugger and kotlin-reflect read these files, and FazePod uses neither.
    packaging { resources { excludes += listOf("DebugProbesKt.bin", "kotlin/**") } }
}

dependencies {
    implementation(project(":core:bluetooth"))
    implementation(project(":core:design"))
    implementation(project(":core:tools"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:popup"))
    implementation(project(":feature:system"))
    implementation(project(":feature:diagnostics"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:widgets"))
    implementation(project(":core:media"))
    implementation(libs.activity)
    implementation(libs.material)
    implementation(libs.lifecycle)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
