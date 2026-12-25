plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
android {
    defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    // This package is the only one that touches Media3: it accepts its unstable parts as a whole, and the version is pinned.
    lint { disable += "UnsafeOptInUsageError" }
}
dependencies {
    api(project(":packages:domain"))
    api(project(":packages:design"))
    api(libs.coroutines.android)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.exif)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext)
}
