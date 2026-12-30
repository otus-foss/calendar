package com.otusfoss.calendar

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import com.otusfoss.calendar.feature.exports.domain.CalendarFileSaver
import com.otusfoss.calendar.feature.exports.domain.ExportedFile
import com.otusfoss.calendar.feature.exports.domain.ExportedFileType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Saves exported calendars through the system's save dialog, shown by the activity in front. */
class AndroidCalendarSaver(
    private val context: Context,
) : CalendarFileSaver {
    /** One dialog for each type, since a dialog keeps the type it was registered with. */
    private var launchers: Map<ExportedFileType, ActivityResultLauncher<String>> = emptyMap()
    private var pending: CompletableDeferred<Uri?>? = null

    /** Registers the dialogs for [activity]; call it from `onCreate`, before the activity starts. */
    fun attach(activity: ComponentActivity) {
        launchers =
            ExportedFileType.entries.associateWith { type ->
                activity.registerForActivityResult(CreateDocument(type.mimeType)) { pending?.complete(it) }
            }
    }

    override suspend fun save(file: ExportedFile): Boolean? {
        // A second tap opens a second dialog, and only the newest one's file is written.
        pending?.complete(null)
        val chosen = CompletableDeferred<Uri?>()
        pending = chosen
        if (!show(file)) return false
        return chosen.await()?.let { uri -> withContext(Dispatchers.IO) { write(uri, file.bytes) } }
    }

    /** False where no activity is in front, or the device has no save dialog. */
    private fun show(file: ExportedFile): Boolean =
        try {
            launchers[file.type]?.launch(file.name) != null
        } catch (expected: ActivityNotFoundException) {
            false
        }

    /** The dialog has already created the file, so one that cannot be written is deleted again. */
    private fun write(
        uri: Uri,
        bytes: ByteArray,
    ): Boolean =
        try {
            // "wt" cuts off what a longer file, which the user chose to replace, held before.
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: throw IOException("No output for the chosen file")
            true
        } catch (expected: IOException) {
            delete(uri)
            false
        } catch (expected: SecurityException) {
            false
        }

    private fun delete(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
    }
}
