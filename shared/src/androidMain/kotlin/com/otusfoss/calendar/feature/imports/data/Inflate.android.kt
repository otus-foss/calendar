package com.otusfoss.calendar.feature.imports.data

import java.util.zip.DataFormatException
import java.util.zip.Inflater

internal actual fun inflate(
    data: ByteArray,
    size: Int,
): ByteArray? {
    val inflater = Inflater(true)
    return try {
        inflater.setInput(data)
        // A stream that goes on past the size would give its first part as the whole entry.
        ByteArray(size).takeIf { inflater.inflate(it) == size && inflater.finished() }
    } catch (expected: DataFormatException) {
        null
    } finally {
        inflater.end()
    }
}
