package com.otusfoss.calendar.feature.exports

import com.otusfoss.calendar.feature.exports.data.zipArchive
import kotlinx.datetime.LocalDateTime
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

/** The archives are read with Java's own ZIP code, which also checks each file's checksum. */
class ZipArchiveTest {
    private val now = LocalDateTime(2026, 12, 24, 9, 30, 10)

    private fun read(archive: ByteArray): List<Triple<String, String, LocalDateTime>> =
        ZipInputStream(archive.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }
                .map { entry ->
                    val time = LocalDateTime.parse(entry.timeLocal.toString())
                    Triple(entry.name, zip.readBytes().decodeToString(), time)
                }.toList()
        }

    @Test
    fun everyFileComesBackWithItsNameAndTime() {
        val archive = zipArchive(listOf("Wörk.ics" to "é".encodeToByteArray(), "Empty.ics" to ByteArray(0)), now)

        assertEquals(listOf(Triple("Wörk.ics", "é", now), Triple("Empty.ics", "", now)), read(archive))
    }
}
