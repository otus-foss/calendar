plugins {
    id("otus.quality")
}

// CI runs each part of checkAll as its own parallel job.
tasks.register("checkTooling") {
    group = "verification"
    dependsOn("qualityCheck")
}

tasks.register("checkAndroidBuild") {
    group = "verification"
    dependsOn(":androidApp:lintDebug", ":androidApp:assembleDebug")
}

tasks.register("checkTests") {
    group = "verification"
    dependsOn(":androidApp:testDebugUnitTest", ":shared:testAndroidHostTest")
}

tasks.register("checkAll") {
    group = "verification"
    description = "Run portable quality checks, Android lint, debug compilation, and tests."
    dependsOn("checkTooling", "checkAndroidBuild", "checkTests")
}
