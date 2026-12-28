package com.otusfoss.calendar

import com.otusfoss.calendar.feature.imports.domain.CalendarFilePicker
import com.otusfoss.calendar.feature.imports.domain.MAX_FILE_BYTES
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.readWithinLimit
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy

/** Picks files with the system's document picker, which hands over copies of them. */
internal class IosCalendarFiles : CalendarFilePicker {
    /** Held here, since the picker keeps its delegate only weakly. */
    private var picking: PickerDelegate? = null

    override suspend fun pick(): List<PickedFile> {
        val screen = topScreen() ?: return emptyList()
        val delegate = PickerDelegate()
        picking = delegate
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        picker.allowsMultipleSelection = true
        picker.delegate = delegate
        screen.presentViewController(picker, animated = true, completion = null)
        val urls = delegate.picked.await()
        picking = null
        return withContext(Dispatchers.IO) { readWithinLimit(urls, ::readFile) }
    }
}

/** The screen a picker opens over. */
internal fun topScreen(): UIViewController? =
    generateSequence(UIApplication.sharedApplication.keyWindow?.rootViewController) { it.presentedViewController }
        .lastOrNull()

/** Waits for what the user picks in a document picker, which is nothing when they cancel. */
internal class PickerDelegate :
    NSObject(),
    UIDocumentPickerDelegateProtocol {
    val picked = CompletableDeferred<List<NSURL>>()

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        picked.complete(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        picked.complete(emptyList())
    }
}

/**
 * Reads the file at [url], also one another app shares from its own folder; without its bytes when it
 * holds more than [limit].
 */
@OptIn(ExperimentalForeignApi::class)
internal fun readFile(
    url: NSURL,
    limit: Int = MAX_FILE_BYTES,
): PickedFile {
    val scoped = url.startAccessingSecurityScopedResource()
    try {
        // Mapped rather than loaded, so a huge file is measured before it takes any memory.
        val data = NSData.dataWithContentsOfURL(url, options = NSDataReadingMappedIfSafe, error = null)
        return PickedFile(url.lastPathComponent.orEmpty(), data?.copied(limit))
    } finally {
        if (scoped) url.stopAccessingSecurityScopedResource()
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.copied(limit: Int): ByteArray? {
    if (length > limit.toULong()) return null
    val copy = ByteArray(length.toInt())
    if (copy.isNotEmpty()) copy.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return copy
}
