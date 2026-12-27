package com.otusfoss.calendar.core.files

/** The checksum ZIP uses, CRC-32. */
internal fun ByteArray.crc32(): Int =
    fold(-1) { crc, byte -> (crc ushr Byte.SIZE_BITS) xor CRC_STEPS[(crc xor byte.toInt()) and BYTE] }.inv()

/** What each value of a byte does to the checksum. */
private val CRC_STEPS =
    IntArray(BYTE + 1) { byte ->
        (0 until Byte.SIZE_BITS).fold(byte) { rest, _ ->
            if (rest and 1 == 0) rest ushr 1 else (rest ushr 1) xor CRC_POLYNOMIAL
        }
    }

private const val BYTE = 0xFF
private const val CRC_POLYNOMIAL = 0xEDB88320.toInt()
