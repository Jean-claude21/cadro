plugins { alias(libs.plugins.android.library) }
dependencies {
    api(project(":packages:domain"))
    api(libs.coroutines.android)
    implementation(libs.mlkit.faces)
    implementation(libs.mlkit.person)
}
