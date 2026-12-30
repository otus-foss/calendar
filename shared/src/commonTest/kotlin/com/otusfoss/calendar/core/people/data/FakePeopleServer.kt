package com.otusfoss.calendar.core.people.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext

/** A JMAP server with one account of contacts, principals, and their busy times. */
internal class FakePeopleServer {
    val cards = mutableListOf<JsonObject>()
    val principals = mutableListOf<JsonObject>()

    /** Busy periods by principal id; the server refuses to tell about a principal without an entry. */
    val busy = mutableMapOf<String, List<JsonObject>>()

    /** Whether people may look each other up, which Stalwart starts without. */
    var directory = true
    var availability = true
    var offline = false

    /** Never answers. */
    var silent = false

    /** The names of every method asked, and the arguments of each availability call. */
    val methods = mutableListOf<String>()
    val spans = mutableListOf<JsonObject>()

    fun TestScope.connections(logins: InMemoryLoginStore): JmapConnections =
        JmapConnections(JmapClient(engine(this)), logins, EmptyCoroutineContext)

    private fun engine(scope: TestScope) =
        MockEngine(
            MockEngineConfig().apply {
                dispatcher = StandardTestDispatcher(scope.testScheduler)
                addHandler { request ->
                    if (offline) throw IOException("No network")
                    if (silent) awaitCancellation()
                    val json = headersOf(HttpHeaders.ContentType, "application/json")
                    if (request.url.encodedPath == "/jmap/session") {
                        respond(session(), headers = json)
                    } else {
                        respond(answer((request.body as TextContent).text), headers = json)
                    }
                }
            },
        )

    private fun session(): String {
        val offered =
            listOfNotNull(CONTACTS, PRINCIPALS, AVAILABILITY.takeIf { availability })
                .associateWith { "{}" }
                .entries
                .joinToString { (capability, value) -> "\"$capability\":$value" }
        val primary = listOf(CONTACTS, PRINCIPALS, AVAILABILITY).joinToString { "\"$it\":\"a\"" }
        return """{"capabilities":{"urn:ietf:params:jmap:core":{"maxObjectsInGet":500,"maxCallsInRequest":16},$offered},
            "accounts":{"a":{"name":"alex@cal.test","isPersonal":true,"isReadOnly":false,"accountCapabilities":{$offered}}},
            "primaryAccounts":{$primary},"username":"alex@cal.test","apiUrl":"/jmap/","state":"s"}"""
    }

    private fun answer(body: String): String {
        val calls =
            Json
                .parseToJsonElement(body)
                .jsonObject
                .getValue("methodCalls")
                .jsonArray
        val results = mutableMapOf<String, JsonObject>()
        val responses =
            calls.map { call ->
                val (name, arguments, id) = call.jsonArray
                val method = name.jsonPrimitive.content
                methods += method
                val (answered, response) = call(method, arguments.jsonObject, results)
                if (answered != "error") results[id.jsonPrimitive.content] = response
                JsonArray(listOf(JsonPrimitive(answered), response, id))
            }
        return """{"methodResponses":${JsonArray(responses)},"sessionState":"s"}"""
    }

    private fun call(
        method: String,
        arguments: JsonObject,
        results: Map<String, JsonObject>,
    ): Pair<String, JsonObject> {
        val reference = arguments["#ids"]?.jsonObject
        val source = reference?.let { results[it.getValue("resultOf").jsonPrimitive.content] }
        if (reference != null && source == null) return error("invalidResultReference")
        val ids = (source?.get("ids") ?: arguments["ids"]) as? JsonArray
        return when (method) {
            "ContactCard/query" -> method to found(cards.map { it.getValue("id") })
            "ContactCard/get" -> method to listed(cards, ids)
            "Principal/get" -> method to listed(principals, ids)
            "Principal/query" -> if (directory) method to query(arguments) else error("forbidden")
            "Principal/getAvailability" -> times(method, arguments)
            else -> error("unknownMethod")
        }
    }

    private fun query(arguments: JsonObject): JsonObject {
        val filter = arguments.getValue("filter").jsonObject
        // One condition is sent as it is, several as an OR of them.
        val conditions = filter["conditions"]?.jsonArray ?: listOf(filter)
        val wanted = conditions.map { it.jsonObject.getValue("email") }
        return found(principals.filter { it["email"] in wanted }.map { it.getValue("id") })
    }

    private fun times(
        method: String,
        arguments: JsonObject,
    ): Pair<String, JsonObject> {
        spans += arguments
        val periods = busy[arguments.getValue("id").jsonPrimitive.content] ?: return error("forbidden")
        return method to JsonObject(mapOf("list" to JsonArray(periods)))
    }

    private fun found(ids: List<JsonElement>) =
        JsonObject(mapOf("queryState" to JsonPrimitive("s"), "ids" to JsonArray(ids), "position" to JsonPrimitive(0)))

    private fun listed(
        objects: List<JsonObject>,
        ids: JsonArray?,
    ) = JsonObject(
        mapOf(
            "state" to JsonPrimitive("s"),
            "list" to JsonArray(objects.filter { ids == null || it["id"] in ids }),
            "notFound" to JsonArray(emptyList()),
        ),
    )

    private fun error(type: String) = "error" to JsonObject(mapOf("type" to JsonPrimitive(type)))

    private companion object {
        const val CONTACTS = "urn:ietf:params:jmap:contacts"
        const val PRINCIPALS = "urn:ietf:params:jmap:principals"
        const val AVAILABILITY = "urn:ietf:params:jmap:principals:availability"
    }
}
