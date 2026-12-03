plugins {
    alias(libs.plugins.modular.android.library)
    alias(libs.plugins.modular.compose)
}

android {
    namespace = "feature.launcher"
}
dependencies {
    implementation(libs.compose.activity)
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:util"))
    implementation(libs.icons.fontawesome)
    implementation(libs.reorderable)
    testImplementation(testFixtures(project(":core:data")))
    testImplementation(testFixtures(project(":core:ui")))
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.test.compose.ui.testManifest)
}

/**
 * The full launcher suite fills its fixed test heap with Robolectric and MockK state by the end
 * of the run. Forking in groups releases that state between workers without a JVM per class;
 * eight is the largest group that stays under the heap.
 */
private val launcherTestClassesPerFork: Long = 8L

unitTestForking {
    classesPerFork.set(launcherTestClassesPerFork)
}
