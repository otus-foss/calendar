package com.otusfoss.calendar.feature.exports.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarTextTest {
    private fun written(write: CalendarText.() -> Unit): String = CalendarText().apply(write).toString()

    @Test
    fun aLongLineFoldsWithoutCuttingACharacter() {
        val title = "🎂".repeat(40) + "é".repeat(80)

        val lines = written { text("SUMMARY", title) }.removeSuffix("\r\n").split("\r\n")

        assertTrue(lines.size > 1)
        lines.forEach { assertTrue(it.encodeToByteArray().size in 1..75, it) }
        // A cut character would not come back from its bytes.
        lines.forEach { assertEquals(it, it.encodeToByteArray().decodeToString(throwOnInvalidSequence = true)) }
        assertEquals("SUMMARY:$title", lines.first() + lines.drop(1).joinToString("") { it.removePrefix(" ") })
    }

    @Test
    fun aLineOf75BytesStaysWhole() {
        assertEquals("X:${"a".repeat(73)}\r\n", written { text("X", "a".repeat(73)) })
        assertEquals("X:${"a".repeat(73)}\r\n a\r\n", written { text("X", "a".repeat(74)) })
    }

    @Test
    fun freeTextIsEscaped() {
        assertEquals("X:a\\, b\\; c\\\\n\\nd: \"e\"\r\n", written { text("X", "a, b; c\\n\nd: \"e\"") })
    }

    @Test
    fun everyKindOfLineBreakStaysInsideItsLine() {
        listOf("\r\n", "\n", "\r", "\u2028", "\u2029").forEach { end ->
            assertEquals("X:a\\nBEGIN:VALARM\r\n", written { text("X", "a${end}BEGIN:VALARM") })
        }
        assertEquals("X:ab\r\n", written { text("X", "a\u0000\u0085\u000Bb") })
    }

    @Test
    fun aParameterCannotEndItself() {
        val name = Parameter("CN", "Eve\";ROLE=CHAIR:mailto:x@x.test\r\nMETHOD:REQUEST^")

        assertEquals(
            "ATTENDEE;CN=\"Eve^';ROLE=CHAIR:mailto:x@x.test^nMETHOD:REQUEST^^\":mailto:eve@cal.test",
            written { uri("ATTENDEE", "mailto:eve@cal.test", name) }.unfolded().single(),
        )
    }

    @Test
    fun anAddressThatIsNoneIsLeftOut() {
        assertEquals("", written { uri("URL", "https://a.test/\r\nMETHOD:REQUEST") })
        assertEquals("", written { uri("URL", "just words") })
        assertEquals("", written { text("X", "") })
    }
}
