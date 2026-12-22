package com.otusfoss.calendar.core.events.data

/** The words of a text as search compares them: lowercase and without accents. */
internal fun String.searchWords(): List<String> = folded().split(BETWEEN_WORDS).filter { it.isNotEmpty() }

private fun String.folded(): String =
    lowercase()
        .replace("ß", "ss")
        .filterNot { it in COMBINING_MARKS }
        .map { PLAIN[it] ?: it }
        .joinToString("")

private val BETWEEN_WORDS = Regex("[^\\p{L}\\p{N}]+")

// Accents written as characters of their own, as some systems store them.
private val COMBINING_MARKS = '\u0300'..'\u036F'

private val PLAIN: Map<Char, Char> =
    mapOf(
        'a' to "àáâãäåāăą",
        'c' to "çćĉċč",
        'd' to "ďđ",
        'e' to "èéêëēĕėęě",
        'g' to "ĝğġģ",
        'h' to "ĥħ",
        'i' to "ìíîïĩīĭįı",
        'j' to "ĵ",
        'k' to "ķ",
        'l' to "ĺļľŀł",
        'n' to "ñńņň",
        'o' to "òóôõöøōŏő",
        'r' to "ŕŗř",
        's' to "śŝşšș",
        't' to "ţťŧț",
        'u' to "ùúûüũūŭůűų",
        'w' to "ŵ",
        'y' to "ýÿŷ",
        'z' to "źżž",
    ).flatMap { (plain, accented) -> accented.map { it to plain } }.toMap()
