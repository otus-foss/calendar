package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.otusfoss.calendar.feature.sidebar.domain.InstalledBuild
import com.otusfoss.calendar.feature.sidebar.domain.ReleaseChannel

@Composable
internal actual fun rememberInstalledBuild(): InstalledBuild? {
    val context = LocalContext.current
    return remember(context) {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        version?.let { InstalledBuild(channelOf(context.packageName), it) }
    }
}

/** A debug or nightly build installs beside the release under a suffixed package name. */
private fun channelOf(packageName: String): ReleaseChannel =
    when {
        packageName.endsWith(".dev") -> ReleaseChannel.Dev
        packageName.endsWith(".nightly") -> ReleaseChannel.Nightly
        else -> ReleaseChannel.Stable
    }
