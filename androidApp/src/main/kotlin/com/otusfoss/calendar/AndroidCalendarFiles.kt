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
import com.otusfoss.calendar.feature.imports.domain.readWithinLimit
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
        return readWithinLimit(result.await()) { uri, room -> read(uri, room) }
    }

    /** The file at [uri], without its bytes when it cannot be read or holds more than [limit]. */
    suspend fun read(
        uri: Uri,
        limit: Int = MAX_FILE_BYTES,
    ): PickedFile =
        withContext(Dispatchers.IO) {
            // Another app answers for the address, and it can fail with any runtime exception.
            val bytes =
                try {
                    context.contentResolver.openInputStream(uri)?.use { it.readAtMost(limit) }
                } catch (expected: IOException) {
                    null
                } catch (expected: RuntimeException) {
                    null
                }
            PickedFile(name(uri), bytes)
        }

    /** What the file's app calls it, or else the end of its address. */
    private fun name(uri: Uri): String = displayName(uri)?.ifBlank { null } ?: uri.lastPathSegment ?: FALLBACK_NAME

    private fun displayName(uri: Uri): String? =
        try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { row -> if (row.moveToFirst()) row.getString(0) else null }
        } catch (expected: RuntimeException) {
            null
        }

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
