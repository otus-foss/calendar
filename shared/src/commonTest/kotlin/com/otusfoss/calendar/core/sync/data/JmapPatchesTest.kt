package com.otusfoss.calendar.core.sync.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class JmapPatchesTest {
    private val event =
        json("""{"title":"Lunch","keywords":{"a/b":true,"c~d":true},"locations":{"1":{"name":"Cafe"}}}""")

    @Test
    fun aKeyWithoutASlashSetsAProperty() {
        assertEquals("Dinner", event.patched(json("""{"title":"Dinner"}""")).titleText())
    }

    @Test
    fun aPathReachesInsideAndKeepsTheRest() {
        val patched = event.patched(json("""{"locations/1/name":"Office","locations/2":{"name":"Home"}}"""))

        assertEquals(json("""{"1":{"name":"Office"},"2":{"name":"Home"}}"""), patched["locations"])
    }

    @Test
    fun tildeOneIsASlashAndTildeZeroATilde() {
        val patched = event.patched(json("""{"keywords/a~1b":null,"keywords/c~0d":false}"""))

        assertEquals(json("""{"c~d":false}"""), patched["keywords"])
    }

    @Test
    fun nullRemovesWhatItNames() {
        val patched = event.patched(json("""{"title":null,"locations/1":null,"missing":null}"""))

        assertEquals(json("""{"keywords":{"a/b":true,"c~d":true},"locations":{}}"""), patched)
    }

    @Test
    fun aPathWhoseParentIsMissingChangesNothing() {
        assertEquals(event, event.patched(json("""{"alerts/1/action":"display","title/x":1}""")))
    }

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun JsonObject.titleText() = text("title")
}
