package com.otusfoss.calendar.core.people.data

/** This text in lower case and without accents, so that `König` and `konig` compare as one. */
internal expect fun String.folded(): String

/** The words of a name, an address, or a typed query: its runs of letters and digits, folded. */
internal fun String.words(): List<String> =
    folded()
        .map { if (it.isLetterOrDigit()) it else ' ' }
        .joinToString("")
        .split(' ')
        .filter { it.isNotEmpty() }
