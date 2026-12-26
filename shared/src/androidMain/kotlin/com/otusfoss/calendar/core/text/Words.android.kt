package com.otusfoss.calendar.core.text

import java.text.Normalizer

internal actual fun String.withoutAccents(): String =
    Normalizer
        .normalize(this, Normalizer.Form.NFD)
        .replace(ACCENTS, "")

private val ACCENTS = Regex("\\p{Mn}+")
