plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
android {
    namespace = "digital.kete.cadro"
    compileSdk = 37
    defaultConfig {
        applicationId = "digital.kete.cadro"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("CADRO_VERSION_CODE") ?: "3").toInt()
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    androidResources { localeFilters += listOf("en", "fr") }
    // The release key lives outside the repository; without it the release build is not signed.
    val keystore = System.getenv("CADRO_KEYSTORE")
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storePassword = System.getenv("CADRO_KEYSTORE_PASSWORD")
        keyAlias = "cadro"
        keyPassword = System.getenv("CADRO_KEYSTORE_PASSWORD")
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { textReport = true; warningsAsErrors = false; abortOnError = true; checkDependencies = true; error += "HardcodedText"; error += "MissingTranslation"; error += "ExtraTranslation" }
}
dependencies {
    implementation(project(":packages:domain"))
    implementation(project(":packages:design"))
    implementation(project(":packages:storage"))
    implementation(project(":packages:media"))
    implementation(project(":packages:camera"))
    implementation(project(":packages:voice"))
    implementation(project(":packages:vision"))
    implementation(project(":packages:link"))
    implementation(libs.activity.compose)
    implementation(libs.appcompat)
    implementation(libs.splashscreen)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.rules)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.uiautomator)
    debugImplementation(libs.compose.test.manifest)
}
