plugins {
    id("otus.kmp-app")
    alias(libs.plugins.kotlinSerialization)
    alias(appLibs.plugins.sqldelight)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material)
            implementation(libs.compose.ui)
            implementation(libs.compose.resources)
            implementation(libs.navigation.event.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(appLibs.sqldelight.runtime)
            api(libs.kotlinx.datetime)
            api(libs.otus.accounts)
            api(libs.otus.avatar)
            api(libs.otus.avatar.ui)
            api(libs.otus.dateformat)
            api(libs.otus.designsystem)
            api(libs.otus.scheduling)
            api(libs.otus.jmap)
            api(libs.otus.jmap.calendars)
            api(libs.otus.settings)
            api(libs.otus.storage)
            implementation(libs.otus.jmap.contacts)
            implementation(libs.otus.jscontact)
        }
        androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(appLibs.sqldelight.native.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        getByName("androidHostTest").dependencies {
            implementation(kotlin("reflect"))
            implementation(libs.robolectric)
            implementation(appLibs.sqldelight.sqlite.driver)
        }
    }
}

// Data files Calendar ships with, such as its changelog.
compose.resources { packageOfResClass = "com.otusfoss.calendar.resources" }

// The device's copy of each login's calendars; core/cache reads and writes it.
sqldelight {
    databases {
        create("CalendarDatabase") {
            packageName.set("com.otusfoss.calendar.core.cache")
        }
    }
}
