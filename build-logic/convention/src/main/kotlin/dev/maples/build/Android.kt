package dev.maples.build

import androidx.baselineprofile.gradle.consumer.BaselineProfileConsumerExtension
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import java.io.FileInputStream
import java.util.Properties
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.logging.LogLevel
import org.gradle.api.provider.Property
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

private val javaVersion = JavaVersion.VERSION_17
private const val JVM_TOOLCHAIN_VERSION = 21
private const val COMPILE_SDK = 37
private const val MIN_SDK = 32
private const val UNIT_TEST_IMPLEMENTATION = "testImplementation"
private const val TEST_FIXTURES_IMPLEMENTATION = "testFixturesImplementation"
private const val MOCKK_ALIAS = "test.mockk"

// Robolectric's documented Java 17+ flag; API 36's ApplicationSharedMemory reads jdk.internal.access.
private const val ROBOLECTRIC_JVM_ARG = "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED"

// Robolectric keeps a sandbox per test class, so the full launcher suite outgrows the 512 MB default.
private const val UNIT_TEST_MAX_HEAP = "1g"

private const val UNIT_TEST_FORKING_EXTENSION = "unitTestForking"
private const val NO_FORKING: Long = 0

private val sharedTestLibraryAliases = listOf(
    "test.junit",
    "test.kotlinx.coroutines.test",
    MOCKK_ALIAS,
)

private val sharedFixtureLibraryAliases = sharedTestLibraryAliases + listOf("kotlinx.coroutines.core", "util.timber")

private val unitTestLibraryAliases = sharedTestLibraryAliases + listOf(
    "test.robolectric",
    "test.turbine",
)

/** The test JVM forking settings a module sets; a module that sets none keeps one JVM per suite. */
abstract class UnitTestForkingExtension {
    /** The test classes each test JVM runs before forking, or [NO_FORKING] to never fork. */
    abstract val classesPerFork: Property<Long>
}

internal fun configureAndroid(target: Project, commonExtension: CommonExtension) {
    val unitTestForking: UnitTestForkingExtension =
        target.extensions.create(UNIT_TEST_FORKING_EXTENSION, UnitTestForkingExtension::class.java)
    unitTestForking.classesPerFork.convention(NO_FORKING)
    commonExtension.apply {
        compileSdk = COMPILE_SDK

        defaultConfig.apply {
            minSdk = MIN_SDK
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            vectorDrawables.useSupportLibrary = true
        }

        compileOptions.apply {
            sourceCompatibility = javaVersion
            targetCompatibility = javaVersion
        }

        buildFeatures.buildConfig = true

        testOptions.unitTests.isIncludeAndroidResources = true
        testOptions.unitTests.all { test ->
            test.maxHeapSize = UNIT_TEST_MAX_HEAP
            test.jvmArgs(ROBOLECTRIC_JVM_ARG)
            // Test tasks are configured after the module sets its forking, so the value is final.
            test.forkEvery = unitTestForking.classesPerFork.get()
        }

        target.extensions.configure<KotlinAndroidProjectExtension> {
            jvmToolchain(JVM_TOOLCHAIN_VERSION)
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
            }
        }
    }
}

internal fun configureAndroidSigning(target: Project, applicationExtension: ApplicationExtension) {
    val keystorePropertiesFile = target.rootProject.file("keystore.properties")
    if (!keystorePropertiesFile.exists()) {
        return
    }
    try {
        val keystoreProperties = Properties().apply { load(FileInputStream(keystorePropertiesFile)) }
        applicationExtension.buildTypes.names.forEach { variant ->
            val prefix = if (keystoreProperties.keys.any { (it as String).contains(variant) }) "$variant." else ""
            val config = applicationExtension.signingConfigs.maybeCreate(variant).apply {
                keyAlias = keystoreProperties["${prefix}keyAlias"] as String
                keyPassword = keystoreProperties["${prefix}keyPassword"] as String
                storeFile = target.rootProject.file(keystoreProperties["${prefix}storeFile"] as String)
                storePassword = keystoreProperties["${prefix}storePassword"] as String
            }
            applicationExtension.buildTypes.getByName(variant).signingConfig = config
        }
    } catch (exception: Exception) {
        target.logger.log(LogLevel.WARN, "Failed to read keystore.properties, using default signing config", exception)
    }
}

internal fun Project.configureAndroidBase() {
    val libs: VersionCatalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
    dependencies {
        implementation(libs, "androidx.core.ktx")
        implementation(libs, "kotlinx.coroutines.core")
        implementation(libs, "kotlinx.coroutines.android")

        implementation(libs, "androidx.lifecycle.runtime.ktx")
        implementation(libs, "androidx.lifecycle.viewmodel.compose")
        implementation(libs, "androidx.lifecycle.service")
        annotationProcessor(libs, "androidx.lifecycle.compiler")

        add("implementation", platform(libs.findLibrary("koin.bom").get()))
        implementation(libs, "koin.android")
        implementation(libs, "util.timber")

        add("baselineProfile", project(BASELINE_PROFILE_MODULE_PATH))
    }

    configureUnitTestDependencies()

    extensions.configure<BaselineProfileConsumerExtension> {
        mergeIntoMain = true
        dexLayoutOptimization = true
        saveInSrc = true
    }
}

internal fun Project.configureUnitTestDependencies() {
    val libs: VersionCatalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
    if (configurations.findByName(UNIT_TEST_IMPLEMENTATION) != null) {
        dependencies {
            unitTestLibraryAliases.forEach { testImplementation(libs, it) }
        }
    }
    configurations.matching { it.name == TEST_FIXTURES_IMPLEMENTATION }.configureEach {
        dependencies {
            sharedFixtureLibraryAliases.forEach { alias -> testFixturesImplementation(libs, alias) }
        }
    }
}
