package com.otusfoss.calendar.feature.sidebar.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.calendar.feature.sidebar.domain.InstalledBuild

/** What the platform says about this build; null when it names no version. */
@Composable
internal expect fun rememberInstalledBuild(): InstalledBuild?
