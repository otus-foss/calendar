package com.otusfoss.calendar

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import com.otusfoss.calendar.feature.imports.domain.CalendarFilePicker
import com.otusfoss.calendar.feature.imports.domain.MAX_FILE_BYTES
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Reads calendar files, picked with the system's document picker or handed over by another app. */
class AndroidCalendarFiles(
    private val context: Context,
) : CalendarFilePicker {
    private var launcher: ActivityResultLauncher<Array<String>>? = null
    private var pending: CompletableDeferred<List<Uri>>? = null

    /** Registers the picker for [activity]; call it from `onCreate`, before the activity starts. */
    fun attach(activity: ComponentActivity) {
        launcher = activity.registerForActivityResult(OpenMultipleDocuments()) { pending?.complete(it) }
    }

    override suspend fun pick(): List<PickedFile> {
        val picker = launcher ?: return emptyList()
        val result = CompletableDeferred<List<Uri>>()
        pending = result
        // Some apps give calendar files a general type, so no type is left out.
        picker.launch(arrayOf("*/*"))
        return result.await().map { read(it) }
    }

    /** The file at [uri], without its bytes when it cannot be read or is too large. */
    suspend fun read(uri: Uri): PickedFile =
        withContext(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_FILE_BYTES) }
                PickedFile(name(uri), bytes)
            } catch (expected: IOException) {
                PickedFile(FALLBACK_NAME, bytes = null)
            } catch (expected: SecurityException) {
                PickedFile(FALLBACK_NAME, bytes = null)
            }
        }

    private fun name(uri: Uri): String =
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { row -> if (row.moveToFirst()) row.getString(0) else null }
            ?.ifBlank { null }
            ?: uri.lastPathSegment
            ?: FALLBACK_NAME

    private companion object {
        const val FALLBACK_NAME = "the file"
    }
}

/** Everything in the stream; null when that is more than [limit] bytes. */
private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) return null
        output.write(buffer, 0, count)
    }
}
