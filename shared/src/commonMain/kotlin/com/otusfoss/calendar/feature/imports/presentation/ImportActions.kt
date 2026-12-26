package com.otusfoss.calendar.feature.imports.presentation

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.feature.imports.domain.PlannedFile

/** What the import sheet does. [knownUids] gives the events an account has. */
data class ImportActions(
    val knownUids: (AccountKey) -> Set<String>,
    val onImport: (AccountKey, List<PlannedFile>) -> Unit,
    val onDismiss: () -> Unit,
)
