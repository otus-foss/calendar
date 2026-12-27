package com.otusfoss.calendar.feature.imports.data

import com.otusfoss.calendar.core.files.crc32
import com.otusfoss.calendar.feature.imports.domain.PickedFile

/** Unpacks raw DEFLATE [data] into the [size] bytes it holds; null when it is damaged. */
internal expect fun inflate(
    data: ByteArray,
    size: Int,
): ByteArray?

internal fun ByteArray.isZip(): Boolean = size >= END_SIZE && int(0) == LOCAL_HEADER

/**
 * The calendar files in a ZIP archive, as Google exports them; null when it is damaged. An entry
 * that cannot be unpacked, such as an encrypted one or one [room] has no place for, comes without its
 * bytes.
 */
internal fun ByteArray.unzipCalendars(room: UnpackRoom): List<PickedFile>? =
    try {
        val end = (size - END_SIZE downTo maxOf(0, size - END_SIZE - MAX_COMMENT)).firstOrNull { int(it) == END_RECORD }
        end?.let { entries(count = short(it + END_COUNT), start = int(it + END_START), room) }
    } catch (expected: IndexOutOfBoundsException) {
        // Its offsets lead outside the file.
        null
    }

private fun ByteArray.entries(
    count: Int,
    start: Int,
    room: UnpackRoom,
): List<PickedFile>? {
    var at = start
    val files = mutableListOf<PickedFile>()
    repeat(count) {
        if (int(at) != DIRECTORY_HEADER) return null
        val nameLength = short(at + ENTRY_NAME_LENGTH)
        val name = decodeToString(at + DIRECTORY_SIZE, at + DIRECTORY_SIZE + nameLength)
        if (name.isCalendar()) {
            files += PickedFile(name.substringAfterLast('/'), unpacked(at, room.left))
            room.take(maxOf(int(at + ENTRY_SIZE), int(at + ENTRY_PACKED_SIZE)))
        }
        at += DIRECTORY_SIZE + nameLength + short(at + ENTRY_EXTRA_LENGTH) + short(at + ENTRY_COMMENT_LENGTH)
    }
    return files
}

/** macOS adds a hidden twin of each file under `__MACOSX`. */
private fun String.isCalendar() = endsWith(".ics", ignoreCase = true) && !startsWith("__MACOSX/")

/**
 * What the entry at [at] of the directory holds; null when it takes more than [room], is in no known
 * format, or is not what the directory says it is.
 */
private fun ByteArray.unpacked(
    at: Int,
    room: Int,
): ByteArray? {
    val packed = int(at + ENTRY_PACKED_SIZE)
    val size = int(at + ENTRY_SIZE)
    val header = int(at + ENTRY_HEADER)
    val encrypted = short(at + ENTRY_FLAGS) and 1 != 0
    if (encrypted || minOf(size, packed) < 0 || maxOf(size, packed) > room) return null
    val start = header + LOCAL_SIZE + short(header + LOCAL_NAME_LENGTH) + short(header + LOCAL_EXTRA_LENGTH)
    val data = copyOfRange(start, start + packed)
    val bytes =
        when (short(at + ENTRY_FORMAT)) {
            STORED -> data
            DEFLATED -> inflate(data, size)
            else -> null
        }
    return bytes?.takeIf { it.size == size && it.crc32() == int(at + ENTRY_CHECKSUM) }
}

private fun ByteArray.short(at: Int): Int =
    this[at].toUByte().toInt() or (this[at + 1].toUByte().toInt() shl Byte.SIZE_BITS)

private fun ByteArray.int(at: Int): Int = short(at) or (short(at + 2) shl Short.SIZE_BITS)

/** How much calendar text the archives of one import may still unpack to. */
internal class UnpackRoom {
    var left = MAX_UNPACKED_BYTES
        private set

    /** Counts an entry of [size] that was tried, also when it failed, so damaged ones cannot be tried without end. */
    fun take(size: Int) {
        if (size in 0..left) left -= size
    }
}

/** The most the archives of one import may unpack to, which reading takes several times over in memory. */
internal const val MAX_UNPACKED_BYTES = 16 * 1024 * 1024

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
private const val ENTRY_CHECKSUM = 16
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
