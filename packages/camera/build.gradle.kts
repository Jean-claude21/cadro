plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
dependencies {
    api(project(":packages:domain"))
    api(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.lifecycle.compose)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.video)
    implementation(libs.camera.compose)
}
