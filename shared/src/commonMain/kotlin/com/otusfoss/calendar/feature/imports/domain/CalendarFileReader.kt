package com.otusfoss.calendar.feature.imports.domain

/** Reads [text], the content of the file [fileName]; null when it is no iCalendar file. */
fun readCalendarFile(
    fileName: String,
    text: String,
): CalendarFile? {
    // A line of spaces alone continues the one before it, so only empty ones and those at the start go.
    val lines =
        text
            .removePrefix(BYTE_ORDER_MARK)
            .lineSequence()
            .filter { it.isNotEmpty() }
            .dropWhile { it.isBlank() }
    if (lines.firstOrNull()?.trim()?.equals(BEGIN_CALENDAR, ignoreCase = true) != true) return null
    return CalendarFileReader().apply { lines.unfolded().forEach(::read) }.file(fileName)
}

/** One property, on as many [lines] as the file folds it into. */
private class Property(
    val lines: List<String>,
) {
    private val content = lines.first() + lines.drop(1).joinToString("") { it.drop(1) }

    /** Its name without parameters, such as `DTSTART`. */
    val name = content.takeWhile { it != ':' && it != ';' }.trim().uppercase()

    /** What follows the first colon outside quotes, which a parameter's value may hold. */
    val value: String
        get() {
            var quoted = false
            val colon =
                content.indexOfFirst {
                    if (it == '"') quoted = !quoted
                    it == ':' && !quoted
                }
            return if (colon < 0) "" else content.substring(colon + 1).trim()
        }
}

/** Joins each property with the lines that continue it, which start with a space or a tab. */
private fun Sequence<String>.unfolded(): Sequence<Property> =
    sequence {
        var lines = mutableListOf<String>()
        for (line in this@unfolded) {
            val continues = line.first() == ' ' || line.first() == '\t'
            if (!continues && lines.isNotEmpty()) {
                yield(Property(lines))
                lines = mutableListOf()
            }
            lines += line
        }
        if (lines.isNotEmpty()) yield(Property(lines))
    }

/** One `VEVENT` or `VTIMEZONE`, with what is inside it. */
private class Component(
    val name: String,
) {
    val properties = mutableListOf<Property>()

    /** How many components are open, this one included, such as the alarm of an event. */
    var depth = 0

    /** Its own properties. An alarm has a `UID` too. */
    val own = mutableMapOf<String, Property>()

    fun text(properties: List<Property> = this.properties): String =
        properties.joinToString("") { property -> property.lines.joinToString("") { "$it\r\n" } }
}

private class CalendarFileReader {
    private var calendarName: String? = null
    private var color: String? = null
    private var open: Component? = null
    private val components = mutableListOf<Component>()

    /** What has begun and not ended, the outermost first. */
    private val unended = mutableListOf<String>()
    private var crossed = false

    fun read(property: Property) {
        when (property.name) {
            "BEGIN" -> unended += property.value.uppercase()
            "END" -> if (unended.removeLastOrNull() != property.value.uppercase()) crossed = true
        }
        val component = open
        when {
            component != null -> component.add(property)
            property.name == "BEGIN" -> begin(property)
            property.name in CALENDAR_NAMES -> calendarName = calendarName ?: property.value.unescaped()
            property.name in CALENDAR_COLORS -> color = color ?: property.value
        }
    }

    /** Null for a file that is cut off, or ends something it did not begin. */
    fun file(fileName: String): CalendarFile? {
        if (crossed || unended.isNotEmpty()) return null
        val (events, zones) = components.partition { it.name == EVENT }
        val named = calendarName?.takeIf { it.isNotBlank() } ?: fileName.withoutExtension()
        return CalendarFile(named, events.grouped(), zones.joinToString("") { it.text() }, color)
    }

    private fun begin(property: Property) {
        val name = property.value.uppercase()
        // A file can hold several calendars after each other, whose content counts as one.
        if (name != CALENDAR) open = Component(name).also { it.add(property) }
    }

    private fun Component.add(property: Property) {
        properties += property
        when (property.name) {
            "BEGIN" -> depth++
            "END" -> depth--
            else -> if (depth == 1) own.getOrPut(property.name) { property }
        }
        if (depth > 0) return
        if (name == EVENT || name == TIME_ZONE) components += this
        open = null
    }
}

private fun List<Component>.grouped(): List<FileEvent> =
    groupBy { it.uid() }.flatMap { (uid, components) ->
        if (components.any { RECURRENCE_ID !in it.own }) {
            listOf(FileEvent(uid, components.joinToString("") { it.withUid(uid) }))
        } else {
            components.map { it.alone(uid) }
        }
    }

/** Every event has a `UID`; for a file that lacks one, the same content always gets the same. */
private fun Component.uid(): String =
    own[UID]?.value?.unescaped()?.takeIf { it.isNotEmpty() } ?: text().let { "${it.hashCode()}-${it.length}@otus" }

private fun Component.withUid(uid: String): String =
    if (UID in own) text() else text(properties.take(1) + uidProperty(uid) + properties.drop(1))

/**
 * One date of a series the file does not have, as when the user was invited to that date alone. A
 * server takes only one such date of a series per calendar, so each becomes an event of its own.
 */
private fun Component.alone(series: String): FileEvent {
    val date = own.getValue(RECURRENCE_ID)
    val uid = loneDateUid(series, date.value)
    val rest = properties - listOfNotNull(date, own[UID]).toSet()
    return FileEvent(uid, text(rest.take(1) + uidProperty(uid) + rest.drop(1)))
}

private fun uidProperty(uid: String) = Property(listOf("$UID:${uid.escaped()}"))

/** Text as it was before RFC 5545, section 3.3.11, escaped it. */
private fun String.unescaped(): String =
    ESCAPE.replace(this) { match -> match.value.drop(1).let { if (it.equals("n", ignoreCase = true)) "\n" else it } }

private fun String.escaped(): String = SPECIAL.replace(this) { "\\${it.value}" }.replace("\n", "\\n")

private fun String.withoutExtension(): String = substringBeforeLast('.').ifBlank { this }

private val ESCAPE = Regex("""\\[\\;,nN]""")
private val SPECIAL = Regex("""[\\;,]""")

/** The name most calendars write, and the one of RFC 7986, section 5.1. */
private val CALENDAR_NAMES = setOf("X-WR-CALNAME", "NAME")

/** The color of RFC 7986, section 5.9, and the one Apple writes. */
private val CALENDAR_COLORS = setOf("COLOR", "X-APPLE-CALENDAR-COLOR")

private const val BYTE_ORDER_MARK = "\uFEFF"
private const val CALENDAR = "VCALENDAR"
private const val EVENT = "VEVENT"
private const val TIME_ZONE = "VTIMEZONE"
private const val UID = "UID"
private const val RECURRENCE_ID = "RECURRENCE-ID"
