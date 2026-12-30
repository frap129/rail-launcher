import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.modular.android.application)
    alias(libs.plugins.modular.compose)
    alias(libs.plugins.androidApplication)
}

android {
    namespace = "dev.maples.rail"

    defaultConfig {
        applicationId = "dev.maples.rail"
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("versionName").getOrElse("0.1")
        targetSdk = 37
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }

        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}

dependencies {
    implementation(libs.compose.activity)
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":core:util"))
    implementation(project(":core:lifecycle"))
    implementation(project(":feature:launcher"))
    implementation(project(":feature:settings"))
    implementation(libs.androidx.profileinstaller)
    testImplementation(testFixtures(project(":core:data")))
}

tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.fileTree(rootProject.rootDir) {
            include("**/src/*/res/values*/**/*.xml")
            exclude(
                "**/build/**",
                "**/.git/**",
                "**/.gradle/**",
                "**/.idea/**",
                "**/.kotlin/**",
                "**/src/test*/res/values*/**/*.xml",
                "**/src/androidTest*/res/values*/**/*.xml"
            )
        }
    )
        .withPropertyName("moduleValuesXml")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
