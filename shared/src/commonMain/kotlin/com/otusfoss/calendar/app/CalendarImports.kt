package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.calendar.core.calendars.domain.startingWith
import com.otusfoss.calendar.core.calendars.domain.takesImports
import com.otusfoss.calendar.feature.imports.presentation.ImportActions
import com.otusfoss.calendar.feature.imports.presentation.components.ImportSheet
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** The account list can reach the screen after the sync's status does. */
private val ListFollows = 500.milliseconds

/**
 * The import sheet, over whichever page is open, since a file can also come from another app. It
 * waits for the calendars, which a new login has yet to fetch.
 */
@Composable
internal fun CalendarImports(states: CalendarStates) {
    val services = states.services
    val imports = services.imports
    val draft = imports.draft ?: return
    val all by services.calendars.accounts.collectAsState()
    val sync by services.sync.status.collectAsState()
    val accounts = all.orEmpty().filter { it.takesImports }
    if (accounts.isEmpty()) {
        val logins = states.accounts
        val known = !logins.loading && all != null
        val settled = known && !sync.running
        val none = logins.accounts.isEmpty() && logins.storageError == null
        when {
            known && none -> {
                LaunchedEffect(draft) { imports.refuse() }
            }

            // Accounts that arrive meanwhile end the effect, and the sheet shows.
            settled && sync.loaded && sync.complete -> {
                LaunchedEffect(draft) {
                    delay(ListFollows)
                    imports.refuse()
                }
            }

            // Nobody knows yet what the accounts take, so the file waits for a sync that does.
            settled && sync.problem != null -> {
                LaunchedEffect(draft) { imports.waits() }
            }
        }
        return
    }
    ImportSheet(
        draft,
        accounts,
        initial = accounts.startingWith(states.chosenAccount, all.orEmpty()),
        ImportActions(imports::knownUids, imports::import, imports::dismiss),
    )
}
