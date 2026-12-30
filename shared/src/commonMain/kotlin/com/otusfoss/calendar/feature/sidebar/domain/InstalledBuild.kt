package com.otusfoss.calendar.feature.sidebar.domain

/** The channel a build was released on. */
enum class ReleaseChannel { Dev, Nightly, Stable }

/** The app as installed, which the sidebar's footer names. */
data class InstalledBuild(
    val channel: ReleaseChannel,
    val version: String,
)
