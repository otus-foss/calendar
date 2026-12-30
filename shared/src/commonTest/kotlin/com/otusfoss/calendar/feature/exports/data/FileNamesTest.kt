package com.otusfoss.calendar.feature.exports.data

import kotlin.test.Test
import kotlin.test.assertEquals

class FileNamesTest {
    @Test
    fun calendarsWithTheSameNameGetFilesOfTheirOwn() {
        assertEquals(
            listOf("Work.ics", "work (2).ics", "Work (2) (2).ics", "Work (3).ics"),
            fileNames(listOf("Work", "work", "Work (2)", "Work")),
        )
    }

    @Test
    fun aNameHoldsOnlyWhatEverySystemTakes() {
        assertEquals(
            listOf("Büro 9 5.ics", "etc passwd.ics", "Calendar.ics", "${"a".repeat(59)}.ics"),
            fileNames(listOf("Büro 9/5\n", "../etc/passwd", " . ", "a".repeat(59) + "🎂")),
        )
    }
}
