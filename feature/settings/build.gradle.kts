plugins {
    alias(libs.plugins.modular.android.library)
    alias(libs.plugins.modular.compose)
}

android {
    namespace = "feature.settings"
    testFixtures {
        enable = true
    }
}

dependencies {
    implementation(libs.compose.activity)
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:util"))
    implementation(libs.compose.material.icons.core)
    implementation(libs.icons.fontawesome)
    // The compose compiler plugin also runs on testFixtures and needs the runtime.
    testFixturesImplementation(platform(libs.compose.bom))
    testFixturesImplementation(libs.compose.ui)
    testFixturesImplementation(project(":core:ui"))
    testFixturesImplementation(testFixtures(project(":core:data")))
    testImplementation(testFixtures(project(":core:data")))
    testImplementation(testFixtures(project(":core:ui")))
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.test.compose.ui.testManifest)
}
