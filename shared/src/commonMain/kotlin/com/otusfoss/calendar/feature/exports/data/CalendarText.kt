package com.otusfoss.calendar.feature.exports.data

/**
 * Writes iCalendar text (RFC 5545, section 3.1). Every line goes through [value], which leaves out
 * line breaks and other control characters, so no text from an invitation can add a line of its own.
 */
internal class CalendarText {
    private val written = StringBuilder()

    fun component(
        name: String,
        content: CalendarText.() -> Unit,
    ) {
        value("BEGIN", name)
        content()
        value("END", name)
    }

    /** A property whose [value] is already in the format of its type. None without a value. */
    fun value(
        name: String,
        value: String?,
        vararg parameters: Parameter,
    ) {
        if (value.isNullOrEmpty()) return
        val line = parameters.joinToString("", name, ":$value") { it.text }
        written.appendFolded(line.filterNot(Char::breaksLines))
    }

    /** A property with free text. */
    fun text(
        name: String,
        value: String?,
        vararg parameters: Parameter,
    ) = value(name, value?.escaped(), *parameters)

    /** A property with a web or calendar address; none when [value] is not a URI. */
    fun uri(
        name: String,
        value: String?,
        vararg parameters: Parameter,
    ) = value(name, value?.takeIf(String::isUri), *parameters)

    /** Takes over the lines of [other]. */
    fun append(other: CalendarText) {
        written.append(other.written)
    }

    override fun toString(): String = written.toString()
}

/** A property parameter. One without a value is not written. */
internal class Parameter(
    private val name: String,
    private val values: List<String>,
) {
    constructor(name: String, value: String?) : this(name, listOfNotNull(value))

    val text: String
        get() =
            values
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(",", ";$name=") { it.quoted() }
                .orEmpty()
}

/** Free text as RFC 5545, section 3.3.11, writes it. */
internal fun String.escaped(): String =
    LINE_BREAK
        .replace(this, "\n")
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")

internal fun String.isUri(): Boolean = URI.matches(this)

/** A parameter value cannot hold quotes or line breaks, so RFC 6868 writes them with a caret. */
private fun String.quoted(): String {
    val encoded =
        LINE_BREAK
            .replace(this, "\n")
            .replace("^", "^^")
            .replace("\n", "^n")
            .replace("\"", "^'")
    return if (encoded.any { it in ":;," }) "\"$encoded\"" else encoded
}

/** A tab may stand in a line. Some readers also break lines at the Unicode separators. */
private fun Char.breaksLines(): Boolean = (isISOControl() && this != '\t') || this in SEPARATORS

/** Adds [line] in pieces of at most 75 bytes, and never cuts a character apart. */
private fun StringBuilder.appendFolded(line: String) {
    var room = LINE_BYTES
    var at = 0
    while (at < line.length) {
        val length = if (line[at].isHighSurrogate() && at + 1 < line.length) 2 else 1
        val bytes = line.substring(at, at + length).encodeToByteArray().size
        if (bytes > room) {
            append("\r\n ")
            // The space counts too.
            room = LINE_BYTES - 1
        }
        append(line, at, at + length)
        room -= bytes
        at += length
    }
    append("\r\n")
}

private const val SEPARATORS = "\u2028\u2029"
private val LINE_BREAK = Regex("\r\n|[\r\n$SEPARATORS]")
private val URI = Regex("""[A-Za-z][A-Za-z0-9+.-]*:\S+""")
private const val LINE_BYTES = 75
