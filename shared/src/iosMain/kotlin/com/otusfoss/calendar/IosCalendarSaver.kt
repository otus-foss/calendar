package com.otusfoss.calendar

import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.UIKit.UIDocumentPickerViewController

/** Saves exported calendars with the system's document picker, which copies them from a temporary file. */
internal class IosCalendarSaver : CalendarFileSaver {
    /** Held here, since the picker keeps its delegate only weakly. */
    private var saving: PickerDelegate? = null

    private val folder = NSTemporaryDirectory() + "exports/"

    init {
        // iOS can end Calendar while the save dialog is open, which leaves the export readable here.
        remove(NSURL.fileURLWithPath(folder))
    }

    override suspend fun save(file: ExportedFile): Boolean? {
        val screen = topScreen()
        val source = NSURL.fileURLWithPath(folder + file.name)
        if (screen == null || !withContext(Dispatchers.IO) { file.writeTo(folder, source) }) return false
        val delegate = PickerDelegate()
        saving = delegate
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(source), asCopy = true)
        picker.delegate = delegate
        screen.presentViewController(picker, animated = true, completion = null)
        val saved = delegate.picked.await().isNotEmpty()
        saving = null
        remove(source)
        return if (saved) true else null
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ExportedFile.writeTo(
    folder: String,
    file: NSURL,
): Boolean {
    NSFileManager.defaultManager.createDirectoryAtPath(
        folder,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    return bytes
        .usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        .writeToURL(file, atomically = true)
}

@OptIn(ExperimentalForeignApi::class)
private fun remove(file: NSURL) {
    NSFileManager.defaultManager.removeItemAtURL(file, error = null)
}
