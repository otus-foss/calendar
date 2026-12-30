package com.otusfoss.calendar.feature.exports.data

import kotlinx.datetime.LocalDateTime

/** A ZIP archive of [files] by name, changed [at] this time. They are stored as they are, not packed. */
internal fun zipArchive(
    files: List<Pair<String, ByteArray>>,
    at: LocalDateTime,
): ByteArray {
    val entries = files.map { (name, content) -> ZipEntry(name.encodeToByteArray(), content, at) }
    val starts = entries.runningFold(0) { start, entry -> start + entry.local.size }
    val directory = entries.zip(starts) { entry, start -> entry.inDirectory(start) }
    val end =
        fields(
            INT to END_RECORD,
            SHORT to 0,
            SHORT to 0,
            SHORT to entries.size,
            SHORT to entries.size,
            INT to directory.sumOf { it.size },
            INT to starts.last(),
            SHORT to 0,
        )
    return (entries.map { it.local } + directory + end).joined()
}

private class ZipEntry(
    private val name: ByteArray,
    content: ByteArray,
    at: LocalDateTime,
) {
    /** What both headers say of the file. */
    private val shared =
        fields(
            SHORT to VERSION,
            SHORT to UTF_8_NAMES,
            SHORT to STORED,
            SHORT to at.dosTime,
            SHORT to at.dosDate,
            INT to content.crc32(),
            INT to content.size,
            INT to content.size,
            SHORT to name.size,
            SHORT to 0,
        )

    /** The file with the header before it. */
    val local: ByteArray = listOf(fields(INT to LOCAL_HEADER), shared, name, content).joined()

    /** The entry in the list at the archive's end, for a file that starts at [start]. */
    fun inDirectory(start: Int): ByteArray =
        listOf(
            fields(INT to DIRECTORY_HEADER, SHORT to VERSION),
            shared,
            fields(SHORT to 0, SHORT to 0, SHORT to 0, INT to 0, INT to start),
            name,
        ).joined()
}

/** Numbers by their size in bytes, the lowest byte first. */
private fun fields(vararg fields: Pair<Int, Int>): ByteArray =
    fields
        .flatMap { (size, number) -> List(size) { (number ushr (it * Byte.SIZE_BITS)).toByte() } }
        .toByteArray()

private fun List<ByteArray>.joined(): ByteArray {
    val whole = ByteArray(sumOf { it.size })
    fold(0) { at, part ->
        part.copyInto(whole, at)
        at + part.size
    }
    return whole
}

/** The checksum ZIP uses, CRC-32. */
private fun ByteArray.crc32(): Int =
    fold(-1) { crc, byte -> (crc ushr Byte.SIZE_BITS) xor CRC_STEPS[(crc xor byte.toInt()) and BYTE] }.inv()

/** What each value of a byte does to the checksum. */
private val CRC_STEPS =
    IntArray(BYTE + 1) { byte ->
        (0 until Byte.SIZE_BITS).fold(byte) { rest, _ ->
            if (rest and 1 == 0) rest ushr 1 else (rest ushr 1) xor CRC_POLYNOMIAL
        }
    }

/** In steps of two seconds. */
private val LocalDateTime.dosTime: Int get() = (hour shl HOUR_BITS) or (minute shl MINUTE_BITS) or (second / 2)
private val LocalDateTime.dosDate: Int
    get() = ((year - DOS_START) shl YEAR_BITS) or ((month.ordinal + 1) shl MONTH_BITS) or day

private const val SHORT = 2
private const val INT = 4
private const val LOCAL_HEADER = 0x04034b50
private const val DIRECTORY_HEADER = 0x02014b50
private const val END_RECORD = 0x06054b50
private const val VERSION = 20
private const val UTF_8_NAMES = 0x0800
private const val STORED = 0
private const val BYTE = 0xFF
private const val CRC_POLYNOMIAL = 0xEDB88320.toInt()
private const val HOUR_BITS = 11
private const val MINUTE_BITS = 5
private const val YEAR_BITS = 9
private const val MONTH_BITS = 5
private const val DOS_START = 1980
