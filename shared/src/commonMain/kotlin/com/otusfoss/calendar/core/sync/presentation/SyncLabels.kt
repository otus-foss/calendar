package com.otusfoss.calendar.core.sync.presentation

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.otusfoss.calendar.core.sync.domain.SyncProblem

/** Has screen readers read a warning when it appears, wherever their focus is. */
internal fun Modifier.announced(): Modifier = semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }

/** Why what shows may be behind, in one sentence. */
internal val SyncProblem.notice: String
    get() =
        when (this) {
            SyncProblem.Offline -> "Couldn't reach the server."
            SyncProblem.SignIn -> "The server rejected the sign-in. Reconnect in Settings."
            SyncProblem.Server -> "The server returned an error."
            SyncProblem.Accounts -> "Couldn't load saved accounts."
        }
