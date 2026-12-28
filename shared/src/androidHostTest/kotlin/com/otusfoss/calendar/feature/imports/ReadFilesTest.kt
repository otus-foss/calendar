package com.otusfoss.calendar.feature.imports

import com.otusfoss.calendar.feature.imports.data.MAX_UNPACKED_BYTES
import com.otusfoss.calendar.feature.imports.data.inflate
import com.otusfoss.calendar.feature.imports.data.readFiles
import com.otusfoss.calendar.feature.imports.domain.MAX_FILE_BYTES
import com.otusfoss.calendar.feature.imports.domain.PickedFile
import com.otusfoss.calendar.feature.imports.domain.readWithinLimit
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Archives are made with Java's own ZIP code, so the app's reader is checked against another. */
class ReadFilesTest {
    private fun calendar(uid: String) =
        "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:$uid\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n".encodeToByteArray()

    private fun zip(
        vararg entries: Pair<String, ByteArray>,
        stored: Boolean = false,
    ): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { archive ->
            archive.setComment("Exported")
            entries.forEach { (name, content) ->
                val entry = ZipEntry(name)
                if (stored) {
                    entry.method = ZipEntry.STORED
                    entry.size = content.size.toLong()
                    entry.crc = CRC32().apply { update(content) }.value
                }
                archive.putNextEntry(entry)
                archive.write(content)
                archive.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test
    fun everyCalendarInAnArchiveIsRead() {
        val entries = arrayOf("Export/Wörk.ics" to calendar("a"), "Family.ICS" to calendar("b"))
        listOf(zip(*entries), zip(*entries, stored = true)).forEach { archive ->
            val read = readFiles(listOf(PickedFile("export.zip", archive)))

            assertEquals(listOf("Wörk", "Family"), read.calendars.map { it.name })
            assertEquals(listOf("a", "b"), read.calendars.flatMap { it.events }.map { it.uid })
            assertEquals(emptyList(), read.unreadable)
        }
    }

    @Test
    fun otherFilesInAnArchiveAreLeftOut() {
        val archive =
            zip(
                "__MACOSX/._Family.ics" to ByteArray(4),
                "readme.txt" to ByteArray(4),
                "F.ics" to calendar("a"),
            )

        assertEquals(listOf("F"), readFiles(listOf(PickedFile("export.zip", archive))).calendars.map { it.name })
    }

    @Test
    fun whatCannotBeReadIsNamed() {
        val archive = zip("Family.ics" to calendar("a"))
        val files =
            listOf(
                PickedFile("gone.ics", bytes = null),
                PickedFile("photo.jpg", ByteArray(100)),
                PickedFile("cut.zip", archive.copyOf(archive.size - 30)),
                PickedFile("photos.zip", zip("a.jpg" to ByteArray(4))),
                PickedFile("fine.ics", calendar("b")),
            )

        val read = readFiles(files)

        assertEquals(listOf("gone.ics", "photo.jpg", "cut.zip", "photos.zip"), read.unreadable)
        assertEquals(listOf("fine"), read.calendars.map { it.name })
    }

    @Test
    fun theFilesOfOneImportShareTheLimit() {
        val size = MAX_FILE_BYTES / 2 + 1

        val read =
            readWithinLimit(listOf("first", "second", "third")) { name, room ->
                val needed = if (name == "third") 1 else size
                PickedFile(name, ByteArray(needed).takeIf { needed <= room })
            }

        assertEquals(listOf(true, false, true), read.map { it.bytes != null })
    }

    @Test
    fun archivesShareTheLimitForWhatTheyHold() {
        // Spaces after the calendar make it large, and pack to almost nothing.
        val large = ByteArray(MAX_UNPACKED_BYTES / 2 + 1) { ' '.code.toByte() }
        calendar("a").copyInto(large)
        val files = listOf("One.ics", "Two.ics").map { PickedFile("$it.zip", zip(it to large)) }

        val read = readFiles(files)

        assertEquals(listOf("Two.ics"), read.unreadable)
    }

    @Test
    fun aDamagedEntryIsNamedBesideTheOthers() {
        val archive = zip("Bad.ics" to calendar("a"), "Good.ics" to calendar("b"))
        // The first entry's data starts after its 30 byte header and its name.
        (37..45).forEach { archive[it] = 0x7F }

        val read = readFiles(listOf(PickedFile("export.zip", archive)))

        assertEquals(listOf("Bad.ics"), read.unreadable)
        assertEquals(listOf("Good"), read.calendars.map { it.name })
    }

    @Test
    fun aFoldInsideACharacterKeepsTheCharacter() {
        val bytes = "BEGIN:VCALENDAR\r\nX-WR-CALNAME:Zürich\r\nEND:VCALENDAR\r\n".encodeToByteArray()
        val inside = bytes.indexOf(0xC3.toByte()) + 1
        val folded = bytes.copyOf(inside) + "\r\n ".encodeToByteArray() + bytes.copyOfRange(inside, bytes.size)

        assertEquals("Zürich", readFiles(listOf(PickedFile("c.ics", folded))).calendars.single().name)
    }

    @Test
    fun anEntryThatDoesNotMatchItsChecksumIsNamed() {
        val archive = zip("Bad.ics" to calendar("a"), stored = true)
        // A stored entry's text follows its 30 byte header and its name.
        archive[37 + calendar("a").decodeToString().indexOf("UID:a") + 4] = 'b'.code.toByte()

        assertEquals(listOf("Bad.ics"), readFiles(listOf(PickedFile("export.zip", archive))).unreadable)
    }

    @Test
    fun anEntryThatGoesOnPastItsListedSizeIsNotCutThere() {
        val whole = calendar("a") + calendar("b")
        val packed = ByteArrayOutputStream()
        DeflaterOutputStream(packed, Deflater(Deflater.DEFAULT_COMPRESSION, true)).use { it.write(whole) }

        assertNull(inflate(packed.toByteArray(), calendar("a").size))
        assertContentEquals(whole, inflate(packed.toByteArray(), whole.size))
    }

    @Test
    fun whatAnArchiveUnpacksToIsLimitedAlsoWhenAnEntryFails() {
        val large = calendar("a") + ByteArray(9 * 1024 * 1024) { ' '.code.toByte() }
        val archive = zip("Damaged.ics" to large, "Large.ics" to large, "Small.ics" to calendar("b"))
        (41..49).forEach { archive[it] = 0x7F }

        val read = readFiles(listOf(PickedFile("export.zip", archive)))

        assertEquals(listOf("Damaged.ics", "Large.ics"), read.unreadable)
        assertEquals(listOf("Small"), read.calendars.map { it.name })
    }
}
