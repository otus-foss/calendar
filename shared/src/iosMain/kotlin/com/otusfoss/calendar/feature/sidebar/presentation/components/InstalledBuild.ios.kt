package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.otusfoss.calendar.feature.sidebar.domain.InstalledBuild
import com.otusfoss.calendar.feature.sidebar.domain.ReleaseChannel
import platform.Foundation.NSBundle

@Composable
internal actual fun rememberInstalledBuild(): InstalledBuild? =
    remember {
        val version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
        version?.let { InstalledBuild(ReleaseChannel.Stable, it) }
    }
