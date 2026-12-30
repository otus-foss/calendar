package com.otusfoss.calendar.core.people.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal fun card(
    id: String,
    name: String,
    address: String,
): JsonObject =
    json(
        """{"@type":"Card","version":"1.0","id":"$id","addressBookIds":{"b":true},
        "name":{"full":"$name"},"emails":{"e":{"address":"$address"}}}""",
    )

/** A principal as Stalwart writes one: the address as its name, the person's name as its description. */
internal fun principal(
    id: String,
    name: String,
    address: String,
): JsonObject =
    json(
        """{"id":"$id","type":"individual","name":"$address","description":"$name","email":"$address",
        "capabilities":{"urn:ietf:params:jmap:calendars":
        {"mayGetAvailability":true,"calendarAddress":"mailto:$address"}}}""",
    )

/** A busy period from [start] to [end], both as UTC date-times. */
internal fun period(
    start: String,
    end: String,
    status: String = "unavailable",
): JsonObject = json("""{"utcStart":"$start","utcEnd":"$end","busyStatus":"$status"}""")

private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
