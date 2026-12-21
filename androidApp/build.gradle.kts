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
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
        // Its own app id, so a debug build installs beside the stable app.
        getByName("debug") {
            applicationIdSuffix = ".dev"
        }
    }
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
