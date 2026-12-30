package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.Instant

internal fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true

internal fun JsonObject.number(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

/** The entries of a map of objects, such as `locations`. */
internal fun JsonObject.objects(name: String): Map<String, JsonObject> =
    (this[name] as? JsonObject)
        .orEmpty()
        .mapNotNull { (key, value) -> (value as? JsonObject)?.let { key to it } }
        .toMap()

/** The members of a set, which JSCalendar writes as a map to `true`. */
internal fun JsonObject.members(name: String): List<String> =
    (this[name] as? JsonObject)?.let { set -> set.keys.filter(set::flag) }.orEmpty()

/** The texts and numbers of a list. */
internal fun JsonObject.values(name: String): List<String> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

internal fun JsonObject.moment(name: String): Instant? = text(name)?.let(Instant::parseOrNull)

internal fun String.toTimeOrNull(): LocalDateTime? = LocalDateTime.Formats.ISO.parseOrNull(this)

/** In capitals as iCalendar writes its keywords, or null for text that cannot be one. */
internal fun String.keyword(): String? = takeIf(KEYWORD::matches)?.uppercase()

private val KEYWORD = Regex("[A-Za-z0-9-]+")
