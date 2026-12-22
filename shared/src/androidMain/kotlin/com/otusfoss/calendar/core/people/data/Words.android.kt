package com.otusfoss.calendar.core.people.data

import java.text.Normalizer

internal actual fun String.folded(): String =
    Normalizer
        .normalize(this, Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .lowercase()

private val ACCENTS = Regex("\\p{Mn}+")
