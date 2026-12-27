package com.otusfoss.calendar.core.sync.presentation

import com.otusfoss.calendar.core.sync.domain.SyncProblem

/** Why what shows may be behind, in one sentence. */
internal val SyncProblem.notice: String
    get() =
        when (this) {
            SyncProblem.Offline -> "Couldn't reach the server."
            SyncProblem.SignIn -> "The server rejected the sign-in. Reconnect in Settings."
            SyncProblem.Server -> "The server returned an error."
            SyncProblem.Accounts -> "Couldn't load saved accounts."
        }
