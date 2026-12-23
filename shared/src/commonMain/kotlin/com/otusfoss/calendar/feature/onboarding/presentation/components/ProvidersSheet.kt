package com.otusfoss.calendar.feature.onboarding.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.accounts.presentation.components.Provider
import com.otusfoss.core.accounts.presentation.components.ProvidersSheet

private val providers =
    listOf(
        Provider("Stalwart", "Calendar is built against it", "https://stalw.art"),
        Provider("Any other JMAP server with calendars", "Should work, not tested", "https://jmap.io/software.html"),
    )

/** Core's providers sheet with the servers Calendar connects to. */
@Composable
internal fun CalendarProvidersSheet(onDismiss: () -> Unit) {
    ProvidersSheet(providers, "CalDAV is planned for version 2.", onDismiss)
}
