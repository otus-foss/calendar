package com.otusfoss.calendar.feature.imports.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.calendars.domain.CalendarRepository
import com.otusfoss.calendar.core.calendars.domain.calendars
import com.otusfoss.calendar.core.calendars.presentation.colorsByUse
import com.otusfoss.calendar.core.calendars.presentation.css
import com.otusfoss.calendar.core.calendars.presentation.cssColor
import com.otusfoss.calendar.core.sync.domain.CalendarSync
import com.otusfoss.calendar.feature.imports.domain.CalendarFile
import com.otusfoss.calendar.feature.imports.domain.CalendarFilePicker
import com.otusfoss.calendar.feature.imports.domain.CalendarImporter
import com.otusfoss.calendar.feature.imports.domain.FileImport
import com.otusfoss.calendar.feature.imports.domain.ImportCalendar
import com.otusfoss.calendar.feature.imports.domain.ImportTarget
import com.otusfoss.calendar.feature.imports.domain.OpenedFiles
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.PlannedFile
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The files of one import with what the user chose for them, until they import or dismiss it. */
class ImportDraft(
    val files: List<CalendarFile>,
) {
    /** Set when the sheet first shows, so an account that goes away is not swapped for another. */
    var account by mutableStateOf<AccountKey?>(null)

    val targets = mutableStateMapOf<CalendarFile, ImportTarget>()
}

/**
 * Imports calendars from files the user picks here or opens with this app. It lives as long as the
 * process, in [work], so an import goes on while the user turns the phone or leaves the page.
 */
class ImportState(
    private val importer: CalendarImporter,
    private val calendars: CalendarRepository,
    private val sync: CalendarSync,
    private val toasts: ToastState,
    private val work: CoroutineScope,
    picker: CalendarFilePicker?,
    /** Reads files off the main thread. */
    private val read: suspend (List<PickedFile>) -> OpenedFiles,
) {
    /** What the import sheet shows; null while it is closed. */
    var draft by mutableStateOf<ImportDraft?>(null)
        private set

    /** Lets the user pick files; null where the platform cannot. */
    val pick: (() -> Unit)? = picker?.let { { open(it::pick) } }

    private val importing = Mutex()

    /** Numbers the requests to open files: the last one made, and the one the sheet shows. */
    private var requested = 0
    private var shown = 0

    /** Opens the import sheet with what [files] gives. */
    fun open(files: suspend () -> List<PickedFile>) {
        val request = ++requested
        work.launch {
            val opened = read(files())
            // Files asked for later are shown already, so these come too late.
            if (request < shown) return@launch
            if (opened.unreadable.isNotEmpty()) say(unreadableText(opened.unreadable))
            val (filled, empty) = opened.calendars.partition { it.events.isNotEmpty() }
            if (filled.isNotEmpty()) {
                shown = request
                draft = ImportDraft(filled)
            }
            if (filled.isEmpty() && empty.isNotEmpty()) say("No events in ${empty.first().name}")
        }
    }

    fun knownUids(account: AccountKey): Set<String> = importer.knownUids(account)

    fun dismiss() {
        draft = null
    }

    /** Closes the sheet, as no account takes events. */
    fun refuse() {
        dismiss()
        say("Connect an account to import calendars")
    }

    /** Says why the sheet does not show yet. The draft stays for when the calendars are read. */
    fun waits() = say("Couldn't load calendars")

    /** Imports [files] into [account], one import after the other, and says how it went. */
    fun import(
        account: AccountKey,
        files: List<PlannedFile>,
    ) {
        dismiss()
        work.launch {
            importing.withLock {
                toasts.show(ToastMessage("Importing…", group = Toast.Import, sticky = true))
                val result = importer.import(account, files.imports(), fetchingAsItGrows())
                say(result.text, Toast.Import)
            }
            sync.refresh()
        }
    }

    /**
     * Fetches what an import saved each time that has doubled, so its events show long before the last
     * one is saved, with few more requests. The import never waits for it.
     */
    private fun fetchingAsItGrows(): (Int) -> Unit {
        var fetched = 0
        return { saved ->
            if (saved >= 2 * fetched) {
                fetched = saved
                work.launch { sync.refresh() }
            }
        }
    }

    /** What to send of each file. New calendars whose file has no color get different ones. */
    private fun List<PlannedFile>.imports(): List<FileImport> {
        val colors =
            calendars.accounts.value
                .orEmpty()
                .calendars
                .colorsByUse()
        return filter { it.imports }.mapIndexedNotNull { index, planned ->
            when (val target = planned.target) {
                ImportTarget.NewCalendar -> planned.file.inNewCalendar(colors[index % colors.size])
                is ImportTarget.Existing -> ImportCalendar.Existing(target.calendar.id)
                ImportTarget.Nowhere, ImportTarget.Unset -> null
            }?.let { FileImport(planned.file, planned.fresh, it) }
        }
    }

    private fun CalendarFile.inNewCalendar(fallback: FolderColor) =
        ImportCalendar.New(name, cssColor(color) ?: fallback.css)

    private fun say(
        text: String,
        group: Toast = Toast.Files,
    ) = toasts.show(ToastMessage(text, group = group))

    /** The toasts that replace each other. */
    private enum class Toast { Import, Files }
}
