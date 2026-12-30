package com.otusfoss.calendar.feature.exports.data

import com.otusfoss.calendar.core.sync.data.text
import kotlinx.serialization.json.JsonObject

/**
 * Where the event is. iCalendar has one main place, which every app reads, and a component for each
 * further one. A meeting link has a property of its own.
 */
internal fun CalendarText.places(event: JsonObject) {
    val places = event.objects("locations")
    val main =
        event.text("mainLocationId")?.takeIf { it in places }
            ?: places.entries.firstOrNull { it.value.name != null }?.key
    places[main]?.let {
        text("LOCATION", it.name)
        value("GEO", it.position)
    }
    (places - setOfNotNull(main)).filterValues { it.name != null || it.position != null }.forEach { (id, place) ->
        component("VLOCATION") {
            text("UID", id)
            text("NAME", place.name)
            value("GEO", place.position)
        }
    }
    event.objects("virtualLocations").values.forEach { meeting ->
        uri(
            "CONFERENCE",
            meeting.text("uri"),
            Parameter("VALUE", "URI"),
            Parameter("FEATURE", meeting.members("features").mapNotNull(String::keyword)),
            Parameter("LABEL", meeting.name),
        )
    }
}

private val JsonObject.name: String? get() = text("name")?.ifBlank { null }

/** Latitude and longitude as `GEO` writes them, from a `geo:` address. */
private val JsonObject.position: String?
    get() = text("coordinates")?.let(GEO::find)?.destructured?.let { (latitude, longitude) -> "$latitude;$longitude" }

private val GEO = Regex("""^geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
