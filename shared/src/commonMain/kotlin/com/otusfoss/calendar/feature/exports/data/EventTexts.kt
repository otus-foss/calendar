package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import com.otusfoss.core.jmap.calendars.CalendarEvent

/** What the event says of itself: its title and notes, and how it counts. */
internal fun CalendarText.texts(event: CalendarEvent) {
    val json = event.json
    val language = Parameter("LANGUAGE", json.text("locale")?.keyword()?.let { json.text("locale") })
    text("SUMMARY", event.title, language)
    if (json.text("descriptionContentType")?.startsWith("text/html", ignoreCase = true) == true) {
        text("STYLED-DESCRIPTION", event.notes, Parameter("VALUE", "TEXT"), Parameter("FMTTYPE", "text/html"))
        // For the many apps that only know plain notes.
        text("DESCRIPTION", event.notes.withoutHtml(), Parameter("DERIVED", "TRUE"))
    } else {
        text("DESCRIPTION", event.notes, language)
    }
    value("STATUS", json.text("status")?.keyword())
    value("TRANSP", "TRANSPARENT".takeIf { event.freeBusyStatus == "free" })
    value("CLASS", json.text("privacy")?.let(::classOf))
    value("PRIORITY", json.number("priority")?.takeIf { it in PRIORITIES }?.toString())
    color(json.text("color"))
    value("CATEGORIES", json.members("keywords").joinToString(",") { it.escaped() })
    json.members("categories").forEach { uri("CONCEPT", it, Parameter("VALUE", "URI")) }
    json.objects("relatedTo").forEach { (uid, relation) ->
        text("RELATED-TO", uid, Parameter("RELTYPE", relation.members("relation").firstOrNull()?.keyword()))
    }
}

/** A CSS color, by name or as `#3d6fe3`. */
internal fun CalendarText.color(color: String?) = value("COLOR", color?.takeIf(COLOR::matches))

/** A class other apps do not know hides at least the details. */
private fun classOf(privacy: String): String? =
    when (privacy) {
        "public" -> null
        "secret" -> "CONFIDENTIAL"
        else -> "PRIVATE"
    }

/** The text of HTML notes. */
private fun String.withoutHtml(): String =
    ENTITIES.entries
        .fold(replace(BREAK_TAG, "\n").replace(TAG, "")) { text, (entity, sign) -> text.replace(entity, sign) }
        .replace(BLANK_LINES, "\n\n")
        .trim()

private val COLOR = Regex("[A-Za-z]+|#[0-9A-Fa-f]{6}")
private const val LOWEST_PRIORITY = 9L
private val PRIORITIES = 1L..LOWEST_PRIORITY
private val BREAK_TAG = Regex("<br\\b[^<>]*>|</(p|div|li|tr|h[1-6])>", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^<>]*>")
private val BLANK_LINES = Regex("\n{3,}")

/** The ampersand comes last, so no text turns into an entity on the way. */
private val ENTITIES =
    linkedMapOf("&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&nbsp;" to " ", "&amp;" to "&")
