package com.otusfoss.calendar.core.text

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
}
