package com.otusfoss.calendar.feature.exports.data

/** A file name for each calendar in [names], in their order, such as `Work.ics` and `Work (2).ics`. */
internal fun fileNames(names: List<String>): List<String> =
    names
        .fold(emptyList<String>()) { taken, name ->
            val clean = name.cleaned()
            val numbered = generateSequence(2) { it + 1 }.map { "$clean ($it)" }
            // Many systems keep only one of two names that differ in their capitals.
            taken + (sequenceOf(clean) + numbered).first { free -> taken.none { it.equals(free, ignoreCase = true) } }
        }.map { "$it.ics" }

/** Without what a file name cannot hold on some system. */
private fun String.cleaned(): String =
    map { if (it.isISOControl() || it in FORBIDDEN) ' ' else it }
        .joinToString("")
        .replace(SPACES, " ")
        .trim(' ', '.')
        .take(LONGEST)
        // The cut can leave half of an emoji.
        .trimEnd { it == ' ' || it.isHighSurrogate() }
        .ifEmpty { "Calendar" }

private const val FORBIDDEN = "\\/:*?\"<>|"
private const val LONGEST = 60
private val SPACES = Regex(" +")
