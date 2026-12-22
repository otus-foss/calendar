package com.otusfoss.calendar.app

import com.otusfoss.core.settings.presentation.StoredChoiceState
import com.otusfoss.core.storage.StoredChoice

/** Whether this device has finished the first run, as [store] keeps it. */
class FirstRun(
    store: StoredChoice,
) {
    private val finished =
        StoredChoiceState(store, false, String::toBooleanStrictOrNull, Boolean::toString)

    val isFinished: Boolean get() = finished.value

    internal fun finish() = finished.select(true)
}
