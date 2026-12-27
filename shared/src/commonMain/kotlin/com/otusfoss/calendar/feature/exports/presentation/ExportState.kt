package com.otusfoss.calendar.feature.exports.presentation

import com.otusfoss.calendar.core.calendars.domain.CalendarKey
import com.otusfoss.calendar.feature.exports.domain.CalendarExporter
import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Exports calendars into a file the user saves, and says how it went. It lives as long as the
 * process, in [work], so an export goes on while the user turns the phone or leaves the page.
 */
class ExportState(
    private val exporter: CalendarExporter,
    private val toasts: ToastState,
    private val work: CoroutineScope,
    saver: CalendarFileSaver?,
) {
    // A save dialog creates its file, so a second one over the first would leave that file empty.
    private val turn = Mutex()

    /** Exports the calendars, after any export under way; null where the platform cannot save files. */
    val export: ((List<CalendarKey>) -> Unit)? =
        saver?.let { { calendars -> work.launch { turn.withLock { saveWith(it, calendars) } } } }

    private suspend fun saveWith(
        saver: CalendarFileSaver,
        calendars: List<CalendarKey>,
    ) {
        val export = exporter.export(calendars)
        // A user who closes the save dialog knows that nothing was saved.
        val saved = if (export == null) false else saver.save(export.file) ?: return
        val text = if (export != null && saved) exportedText(export.events) else EXPORT_FAILED
        toasts.show(ToastMessage(text, group = ExportState::class))
    }
}
