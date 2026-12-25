plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}
android { defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    api(project(":packages:domain"))
    api(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext)
}
