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
        ByteArray(size).takeIf { inflater.inflate(it) == size }
    } catch (expected: DataFormatException) {
        null
    } finally {
        inflater.end()
    }
}
