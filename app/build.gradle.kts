plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

// Robolectric's Android runtimes (SDK 34, set in robolectric.properties and @Config, and SDK 35, which
// Robolectric picks for tests that resolve to targetSdk), fetched by Gradle (cached by
// setup-gradle, retried) instead of by Robolectric itself at test time. Robolectric's own download failed
// at random in CI (MavenArtifactFetcher IOException: 59 Robolectric tests red on main on 4 Dec and on
// PR #37). Update the versions with Robolectric: 4.14.1 pins 14-robolectric-10818077-i7 and 15-robolectric-12650502-i7.
// One configuration per runtime: in one configuration Gradle would treat the two versions as a
// conflict and keep only the newer.
val robolectricSdk34: Configuration by configurations.creating { isTransitive = false }
val robolectricSdk35: Configuration by configurations.creating { isTransitive = false }
dependencies {
    robolectricSdk34("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricSdk35("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}
val robolectricSdkDir = layout.buildDirectory.dir("robolectric-sdk")
val copyRobolectricSdk by tasks.registering(Sync::class) {
    from(robolectricSdk34, robolectricSdk35)
    into(robolectricSdkDir)
}

android {
    namespace = "com.asoc.ping"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.asoc.ping"
        minSdk = 31 // Hyle's floor (owner decision, Dec 2026)
        targetSdk = 36
        versionCode = 5
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing comes from the environment only (CI secrets / your shell); never from the repo.
    // Without them the release build is left unsigned and the debug-signed APK is the sideload build.
    val ksPath = System.getenv("CSAPP_KEYSTORE_PATH")
    signingConfigs {
        if (ksPath != null && file(ksPath).exists()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("CSAPP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CSAPP_KEY_ALIAS")
                keyPassword = System.getenv("CSAPP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            all { t ->
                // Robolectric runs offline from the runtime Gradle fetched (above); ROBOLECTRIC_DEPS_DIR overrides it.
                t.dependsOn(copyRobolectricSdk)
                t.systemProperty("robolectric.offline", "true")
                t.systemProperty("robolectric.dependency.dir", System.getenv("ROBOLECTRIC_DEPS_DIR") ?: robolectricSdkDir.get().asFile.absolutePath)
                // Full failure messages in the CI log (reports can't always be downloaded).
                t.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
            }
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Hyle design system: colour system, tokens and Compose cells (see settings.gradle.kts).
    implementation("com.asystemofcells:hyle:0.2.1")

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)

    // Constellation-wide crash-recovery harness (com.asystemofcells:crash-recovery, single-sourced from
    // mbaliga/Shared-Libraries-asoc — see settings.gradle.kts). Local-only: captures an
    // uncaught crash to a private file and shows a recovery screen on next launch instead of
    // bricking. No network dependency, nothing phoned home.
    implementation("com.asystemofcells:crash-recovery:1.8.0")

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.okhttp)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.sqlite.jdbc)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.json.schema.validator)
    // Compose UI tests under Robolectric (room shell behaviour; screenshots in C1c).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Room's MigrationTestHelper reads the exported schema JSONs as assets. Robolectric sees the debug
// variant's merged assets, so the (tiny) schema JSONs ride in debug builds only — never in release.
android.sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")

// Screenshot goldens live with the tests. `recordRoborazziDebug` rewrites them; CI runs
// `verifyRoborazziDebug`, which fails on a visual change that was not re-recorded.
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}
