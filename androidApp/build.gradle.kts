plugins {
    id("otus.android-app")
    id("otus.screenshots")
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(appLibs.androidx.work.runtime)
    implementation(appLibs.sqldelight.android.driver)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test)
    testImplementation(libs.compose.material)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.kotlinx.datetime)
    testImplementation(libs.ktor.client.mock)
    testImplementation(appLibs.androidx.work.testing)
}

android {
    defaultConfig {
        // The nightly workflow increments the release number for changes in Calendar or Core.
        versionCode = providers.gradleProperty("otus.versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("otus.versionName").getOrElse("1.0")
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Its own app id, so a debug or dev build installs beside the stable app.
        getByName("debug") {
            applicationIdSuffix = ".dev"
        }
        // The dev app for daily use on a phone: debug's id and key, so it installs over a debug build,
        // but not debuggable, so Compose runs near release speed. Unshrunk, so it builds about as fast.
        create("dev") {
            initWith(getByName("debug"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "debug"
        }
        // Its own app id, so it installs beside a debug build signed with a different key. Gradle leaves
        // it unsigned; the nightly workflow signs it with apksigner, so the key never reaches Gradle.
        create("nightly") {
            initWith(getByName("release"))
            applicationIdSuffix = ".nightly"
        }
    }
    // The dev build is the debug app for daily use, so it shows debug's name, "Otus Calendar Dev".
    sourceSets.getByName("dev").res.srcDir("src/debug/res")
}

tasks.withType<Test>().configureEach {
    // Keep native UI-test memory bounded on shared machines unless overridden in gradle.properties.
    maxParallelForks =
        providers
            .gradleProperty("otus.test.maxParallelForks")
            .map(String::toInt)
            .orElse(2)
            .get()
}
