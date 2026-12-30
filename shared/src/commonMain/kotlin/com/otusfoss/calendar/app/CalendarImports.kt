package com.otusfoss.calendar.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.otusfoss.calendar.core.calendars.domain.startingWith
import com.otusfoss.calendar.core.calendars.domain.takesImports
import com.otusfoss.calendar.feature.imports.presentation.ImportActions
import com.otusfoss.calendar.feature.imports.presentation.components.ImportSheet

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
        val known = !states.accounts.loading && all != null
        val settled = states.accounts.accounts.isEmpty() || (!sync.running && (sync.loaded || sync.problem != null))
        if (known && settled) LaunchedEffect(draft) { imports.refuse() }
        return
    }
    ImportSheet(
        draft,
        accounts,
        initial = accounts.startingWith(states.chosenAccount, all.orEmpty()),
        ImportActions(imports::knownUids, imports::import, imports::dismiss),
    )
}
