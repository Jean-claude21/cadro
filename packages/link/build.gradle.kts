plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}
android { defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" } }
dependencies {
    api(project(":packages:domain"))
    api(libs.coroutines.android)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext)
}
