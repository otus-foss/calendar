package com.otusfoss.calendar.core.text

/** This text in lower case and without accents, so that `König` and `konig` compare as one. */
internal fun String.folded(): String = withoutAccents().lowercase().replace(OWN_LETTERS) { PLAIN.getValue(it.value) }

/** The words of a name, an address, a title, or a typed query: its runs of letters and digits, folded. */
internal fun String.words(): List<String> = plainWords() ?: folded().split(BETWEEN_WORDS).filter { it.isNotEmpty() }

/**
 * The same words in one pass, or null for a text with anything outside ASCII. Folding a text takes
 * several passes, which the search index would pay for every text of every event.
 */
private fun String.plainWords(): List<String>? {
    val words = mutableListOf<String>()
    var start = 0
    for (index in indices) {
        val char = this[index]
        if (char > LAST_ASCII) return null
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9') continue
        if (index > start) words += substring(start, index).lowercase()
        start = index + 1
    }
    if (start < length) words += substring(start).lowercase()
    return words
}

private const val LAST_ASCII = '\u007F'

internal expect fun String.withoutAccents(): String

private val BETWEEN_WORDS = Regex("[^\\p{L}\\p{N}]+")

/** Letters of their own rather than a plain one with an accent, which taking accents away leaves. */
private val PLAIN =
    mapOf(
        "ß" to "ss",
        "æ" to "ae",
        "œ" to "oe",
        "ø" to "o",
        "đ" to "d",
        "ð" to "d",
        "ħ" to "h",
        "ı" to "i",
        "ł" to "l",
        "ŧ" to "t",
    )

private val OWN_LETTERS = Regex(PLAIN.keys.joinToString("", "[", "]"))
