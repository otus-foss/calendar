package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.feature.imports.domain.MAX_FILE_BYTES
import com.otusfoss.calendar.feature.imports.domain.PickedFile

/** Unpacks raw DEFLATE [data] into the [size] bytes it holds; null when it is damaged. */
internal expect fun inflate(
    data: ByteArray,
    size: Int,
): ByteArray?

internal fun ByteArray.isZip(): Boolean = size >= END_SIZE && int(0) == LOCAL_HEADER

/**
 * The calendar files in a ZIP archive, as Google exports them; null when it is damaged. An entry
 * that cannot be unpacked, such as an encrypted one, comes without its bytes.
 */
internal fun ByteArray.unzipCalendars(): List<PickedFile>? =
    try {
        val end = (size - END_SIZE downTo maxOf(0, size - END_SIZE - MAX_COMMENT)).firstOrNull { int(it) == END_RECORD }
        end?.let { entries(count = short(it + END_COUNT), start = int(it + END_START)) }
    } catch (expected: IndexOutOfBoundsException) {
        // Its offsets lead outside the file.
        null
    }

private fun ByteArray.entries(
    count: Int,
    start: Int,
): List<PickedFile>? {
    var at = start
    var room = MAX_FILE_BYTES.toLong()
    val files = mutableListOf<PickedFile>()
    repeat(count) {
        if (int(at) != DIRECTORY_HEADER) return null
        val nameLength = short(at + ENTRY_NAME_LENGTH)
        val name = decodeToString(at + DIRECTORY_SIZE, at + DIRECTORY_SIZE + nameLength)
        if (name.isCalendar()) {
            val bytes = unpacked(at, room)
            room -= bytes?.size ?: 0
            files += PickedFile(name.substringAfterLast('/'), bytes)
        }
        at += DIRECTORY_SIZE + nameLength + short(at + ENTRY_EXTRA_LENGTH) + short(at + ENTRY_COMMENT_LENGTH)
    }
    return files
}

/** macOS adds a hidden twin of each file under `__MACOSX`. */
private fun String.isCalendar() = endsWith(".ics", ignoreCase = true) && !startsWith("__MACOSX/")

/** What the entry at [at] of the directory holds; null when it takes more than [room] or is in no known format. */
private fun ByteArray.unpacked(
    at: Int,
    room: Long,
): ByteArray? {
    val packed = int(at + ENTRY_PACKED_SIZE)
    val size = int(at + ENTRY_SIZE)
    val header = int(at + ENTRY_HEADER)
    val encrypted = short(at + ENTRY_FLAGS) and 1 != 0
    if (encrypted || packed < 0 || size !in 0..room) return null
    val start = header + LOCAL_SIZE + short(header + LOCAL_NAME_LENGTH) + short(header + LOCAL_EXTRA_LENGTH)
    val data = copyOfRange(start, start + packed)
    return when (short(at + ENTRY_FORMAT)) {
        STORED -> data
        DEFLATED -> inflate(data, size)
        else -> null
    }
}

private fun ByteArray.short(at: Int): Int =
    this[at].toUByte().toInt() or (this[at + 1].toUByte().toInt() shl Byte.SIZE_BITS)

private fun ByteArray.int(at: Int): Int = short(at) or (short(at + 2) shl Short.SIZE_BITS)

private const val LOCAL_HEADER = 0x04034b50
private const val DIRECTORY_HEADER = 0x02014b50
private const val END_RECORD = 0x06054b50

// The sizes of each header before its names, and the longest comment an archive can end with.
private const val LOCAL_SIZE = 30
private const val DIRECTORY_SIZE = 46
private const val END_SIZE = 22
private const val MAX_COMMENT = 0xFFFF

// Where each header keeps what is read here, from its start.
private const val LOCAL_NAME_LENGTH = 26
private const val LOCAL_EXTRA_LENGTH = 28
private const val ENTRY_FLAGS = 8
private const val ENTRY_FORMAT = 10
private const val ENTRY_PACKED_SIZE = 20
private const val ENTRY_SIZE = 24
private const val ENTRY_NAME_LENGTH = 28
private const val ENTRY_EXTRA_LENGTH = 30
private const val ENTRY_COMMENT_LENGTH = 32
private const val ENTRY_HEADER = 42
private const val END_COUNT = 10
private const val END_START = 16

private const val STORED = 0
private const val DEFLATED = 8
