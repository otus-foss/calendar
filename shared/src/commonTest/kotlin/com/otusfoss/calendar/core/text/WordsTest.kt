package com.otusfoss.calendar.core.text

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class WordsTest {
    @Test
    fun accentsAndCaseDoNotCount() {
        assertEquals("cafe konig", "Cafe\u0301 KÖNIG".folded())
        assertEquals("cafe konig", "CAFÉ König".folded())
    }

    @Test
    fun lettersOfTheirOwnReadAsThePlainOnes() {
        assertEquals("lodz strasse aero smorrebrod", "Łódź Straße Ærø Smørrebrød".folded())
    }

    @Test
    fun wordsAreTheRunsOfLettersAndDigits() {
        assertEquals(listOf("nina", "maier", "2", "cal", "test"), "  Nina-Maier.2@cal.test ".words())
        assertEquals(emptyList(), " … -".words())
    }

    @Test
    fun otherScriptsKeepTheirWords() {
        assertEquals(listOf("встреча", "3"), "Встреча №3".words())
        assertEquals(listOf("会議"), "「会議」".words())
    }

    @Test
    fun plainTextReadsAsItDoesBesideAnAccent() {
        val random = Random(seed = 7)
        val plain = List(2_000) { List(random.nextInt(30)) { Char(random.nextInt(128)) }.joinToString("") }
        plain.forEach { text -> assertEquals("$text é".words().dropLast(1), text.words(), text) }
    }

    @Test
    fun aLetterOutsideAsciiAnywhereFoldsTheWholeText() {
        assertEquals(listOf("lunch", "cafe"), "LUNCH Cafe\u0301".words())
        assertEquals(listOf("istanbul", "isparta"), "\u0130stanbul Isparta".words())
        assertEquals(listOf("strasse", "12"), "Straße 12".words())
        assertEquals(listOf("gym", "with", "ruby"), "Gym \uD83D\uDCAA with Ruby".words())
        assertEquals(listOf("room", "שלום", "٣"), "Room שלום ٣".words())
    }
}
