plugins {
    alias(libs.plugins.modular.android.library)
}

android {
    namespace = "core.lifecycle"
}
dependencies {
    implementation(project(":feature:launcher"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:util"))
    implementation(project(":feature:settings"))
    implementation(libs.coil)
    implementation(libs.androidx.room.ktx)
    testImplementation(testFixtures(project(":core:data")))
    testImplementation(testFixtures(project(":feature:settings")))
}
