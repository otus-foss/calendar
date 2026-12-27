package com.otusfoss.calendar.testing

import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A JMAP calendar server in memory, at [host], that can fail in the ways a real one does. */
class FakeCalendarServer(
    val host: String,
) {
    val accounts = LinkedHashMap<String, FakeAccount>()

    var offline = false

    /** Whether every request fails with HTTP 500, as behind a broken database. */
    var broken = false
    var rejectsSignIn = false
    var sessionState = 0

    /** How many objects a get or set takes, ids a query gives, and calls a request holds. */
    var objectLimit = 500
    var queryLimit = 5000
    var callLimit = 16

    /** Whether a query starts at the `position` asked for, as a server must. */
    var pages = true

    /** Whether it reads calendar files, and the files it got. */
    var readsFiles = true
    val files = FakeCalendarFiles()

    /** Every request answered so far, as its method names. */
    val requests = mutableListOf<List<String>>()

    /** Runs before a request is answered, such as to change data while a sync runs. */
    var beforeAnswer: suspend (List<String>) -> Unit = {}

    /** Whether the answer to these methods is lost after the server handled them. */
    var losesAnswer: (List<String>) -> Boolean = { false }

    /** A method error for a call instead of handling it. */
    var methodError: (String, JsonObject) -> String? = { _, _ -> null }

    /** Whether a call answers `serverFail` although it was handled. */
    var failsAfter: (String, JsonObject) -> Boolean = { _, _ -> false }

    /** A `SetError` for one object of a set, by its method name and id or creation id. */
    var setError: (String, String) -> String? = { _, _ -> null }

    fun account(
        id: String,
        name: String,
        own: Boolean = true,
    ): FakeAccount = FakeAccount(id, name, own).also { accounts[id] = it }

    /** How often [method] was called. */
    fun calls(method: String): Int = requests.sumOf { names -> names.count { it == method } }

    fun session(): String =
        buildJsonObject {
            put(
                "capabilities",
                JsonObject(
                    mapOf(
                        CORE to
                            buildJsonObject {
                                put("maxObjectsInGet", JsonPrimitive(objectLimit))
                                put("maxObjectsInSet", JsonPrimitive(objectLimit))
                                put("maxCallsInRequest", JsonPrimitive(callLimit))
                                put("maxSizeUpload", JsonPrimitive(files.uploadLimit))
                            },
                        CALENDARS to JsonObject(emptyMap()),
                    ) + fileReading() + mailReading(accounts.values.firstOrNull { it.mail != null }),
                ),
            )
            put("accounts", JsonObject(accounts.mapValues { (_, account) -> session(account) }))
            val own = accounts.values.firstOrNull { it.own }
            put("primaryAccounts", JsonObject(own?.let { mapOf(CALENDARS to JsonPrimitive(it.id)) }.orEmpty()))
            put("username", JsonPrimitive(own?.name.orEmpty()))
            put("apiUrl", JsonPrimitive("/jmap/"))
            put("uploadUrl", JsonPrimitive("/jmap/upload/{accountId}/"))
            put("state", JsonPrimitive("s$sessionState"))
        }.toString()

    private fun session(account: FakeAccount) =
        buildJsonObject {
            put("name", JsonPrimitive(account.name))
            put("isPersonal", JsonPrimitive(account.own))
            put("isReadOnly", JsonPrimitive(account.readOnly))
            val allowed = JsonObject(mapOf("mayCreateCalendar" to JsonPrimitive(account.mayCreateCalendar)))
            put("accountCapabilities", JsonObject(mapOf(CALENDARS to allowed) + fileReading() + mailReading(account)))
        }

    private fun mailReading(account: FakeAccount?) =
        account?.mail?.let { mapOf(MAIL to JsonObject(emptyMap())) }.orEmpty()

    private fun fileReading() = if (readsFiles) mapOf("$CALENDARS:parse" to JsonObject(emptyMap())) else emptyMap()

    /** Answers one API request. */
    suspend fun answer(body: String): String {
        val request = Json.parseToJsonElement(body).jsonObject
        val calls = request.getValue("methodCalls").jsonArray.map { it.jsonArray }
        val names = calls.map { it[0].jsonPrimitive.content }
        // As real servers do, whatever else a request uses.
        val needed = names.map { if (it.startsWith("Email/") || it.startsWith("Mailbox/")) MAIL else CALENDARS }
        val using = request.getValue("using").jsonArray.map { it.jsonPrimitive.content }
        check(using.containsAll(needed)) { "using lacks one of $needed" }
        beforeAnswer(names)
        requests += names
        val results = mutableMapOf<String, JsonObject>()
        val responses =
            calls.map { (name, arguments, id) ->
                val method = name.jsonPrimitive.content
                val callId = id.jsonPrimitive.content
                val asked = resolved(arguments.jsonObject, results)
                val answer = call(method, asked)
                val (responseName, response) = if (failsAfter(method, asked)) failure("serverFail") else answer
                results[callId] = response
                JsonArray(listOf(JsonPrimitive(responseName), response, JsonPrimitive(callId)))
            }
        if (losesAnswer(names)) throw IOException("The answer was lost")
        return buildJsonObject {
            put("methodResponses", JsonArray(responses))
            put("sessionState", JsonPrimitive("s$sessionState"))
        }.toString()
    }

    /** Replaces `#ids` with what it refers to (RFC 8620, section 3.7). */
    private fun resolved(
        arguments: JsonObject,
        results: Map<String, JsonObject>,
    ): JsonObject {
        val reference = arguments["#ids"]?.jsonObject ?: return arguments
        val source = results.getValue(reference.getValue("resultOf").jsonPrimitive.content)
        val path =
            reference
                .getValue("path")
                .jsonPrimitive.content
                .removePrefix("/")
        return JsonObject(arguments - "#ids" + ("ids" to (source[path] ?: JsonArray(emptyList()))))
    }

    private fun call(
        method: String,
        arguments: JsonObject,
    ): Pair<String, JsonObject> {
        val account = accounts[arguments["accountId"]?.jsonPrimitive?.content]
        val error =
            methodError(method, arguments)
                ?: "accountNotFound".takeIf { account == null }
                ?: "accountReadOnly".takeIf { account?.readOnly == true && method.endsWith("/set") }
                ?: "stateMismatch".takeIf {
                    arguments["ifInState"] !in
                        setOf(
                            null,
                            JsonPrimitive("s${account?.state}"),
                        )
                }
        if (error != null || account == null) return failure(error.orEmpty())
        return when (method) {
            "Calendar/get" -> method to get(account.calendars, "s0", arguments)
            "CalendarEvent/get" -> getEvents(account, arguments)
            "ParticipantIdentity/get" -> method to identities(account)
            "CalendarEvent/changes" -> changes(method, account.history, arguments)
            "CalendarEvent/query" -> method to query(account, arguments)
            "CalendarEvent/parse" -> method to files.parse(arguments)
            "CalendarEvent/set" -> method to set(method, account, arguments).events()
            "Calendar/set" -> method to set(method, account, arguments).calendars()
            else -> account.mail?.let { callMail(method, it, arguments) } ?: failure("unknownMethod")
        }
    }

    private fun callMail(
        method: String,
        mail: FakeMail,
        arguments: JsonObject,
    ): Pair<String, JsonObject>? =
        when (method) {
            "Mailbox/get" -> method to get(mail.mailboxes, "s0", arguments)
            "Email/get" -> method to get(mail.mails, "s${mail.history.state}", arguments)
            "Email/changes" -> changes(method, mail.history, arguments)
            "Email/query" -> method to mail.query(arguments)
            else -> null
        }

    private fun set(
        method: String,
        account: FakeAccount,
        arguments: JsonObject,
    ) = FakeSet(account, arguments) { setError(method, it) }

    private fun failure(type: String) = "error" to JsonObject(mapOf("type" to JsonPrimitive(type)))

    private fun getEvents(
        account: FakeAccount,
        arguments: JsonObject,
    ): Pair<String, JsonObject> {
        val asked = (arguments["ids"] as? JsonArray)?.size ?: account.events.size
        if (asked > objectLimit) return failure("requestTooLarge")
        return "CalendarEvent/get" to get(account.events, "s${account.state}", arguments)
    }

    private fun get(
        objects: Map<String, JsonObject>,
        state: String,
        arguments: JsonObject,
    ): JsonObject {
        val ids = (arguments["ids"] as? JsonArray)?.map { it.jsonPrimitive.content } ?: objects.keys.toList()
        return buildJsonObject {
            put("state", JsonPrimitive(state))
            put("list", JsonArray(ids.mapNotNull(objects::get)))
            put("notFound", strings(ids.filterNot { it in objects }))
        }
    }

    private fun identities(account: FakeAccount) =
        buildJsonObject {
            put("state", JsonPrimitive("s0"))
            put(
                "list",
                JsonArray(
                    account.addresses.mapIndexed { index, address ->
                        buildJsonObject {
                            put("id", JsonPrimitive("i$index"))
                            put("name", JsonPrimitive(account.names[address].orEmpty()))
                            put("calendarAddress", JsonPrimitive("mailto:$address"))
                            put(
                                "isDefault",
                                JsonPrimitive(address == (account.defaultAddress ?: account.addresses.first())),
                            )
                        }
                    },
                ),
            )
            put("notFound", JsonArray(emptyList()))
        }

    private fun changes(
        method: String,
        history: FakeHistory,
        arguments: JsonObject,
    ): Pair<String, JsonObject> {
        val since =
            arguments
                .getValue("sinceState")
                .jsonPrimitive.content
                .removePrefix("s")
                .toIntOrNull()
        // Stalwart does not say `cannotCalculateChanges` for a state it does not know.
        if (since == null || since < history.forgotten || since > history.state) return failure("invalidArguments")
        val changes = history.changesSince(since, arguments["maxChanges"]?.jsonPrimitive?.intOrNull ?: objectLimit)
        return method to
            buildJsonObject {
                put("oldState", JsonPrimitive("s$since"))
                put("newState", JsonPrimitive("s${changes.newState}"))
                put("hasMoreChanges", JsonPrimitive(changes.hasMore))
                put("created", strings(changes.created))
                put("updated", strings(changes.updated))
                put("destroyed", strings(changes.destroyed))
            }
    }

    private fun query(
        account: FakeAccount,
        arguments: JsonObject,
    ): JsonObject {
        val uid: JsonElement = arguments["filter"]?.jsonObject?.get("uid") ?: JsonNull
        val matching =
            account.events
                .filterValues { uid == JsonNull || it["uid"] == uid }
                .keys
                .toList()
        val position = arguments["position"]?.jsonPrimitive?.intOrNull?.takeIf { pages } ?: 0
        val asked = arguments["limit"]?.jsonPrimitive?.intOrNull
        val limit = minOf(asked ?: queryLimit, queryLimit)
        return buildJsonObject {
            put("queryState", JsonPrimitive("s${account.state}"))
            put("ids", strings(matching.drop(position).take(limit)))
            put("position", JsonPrimitive(if (position < matching.size) position else 0))
            if (asked == null || limit < asked) put("limit", JsonPrimitive(limit))
        }
    }

    private fun strings(values: List<String>) = JsonArray(values.map(::JsonPrimitive))

    private companion object {
        const val CORE = "urn:ietf:params:jmap:core"
        const val CALENDARS = "urn:ietf:params:jmap:calendars"
        const val MAIL = "urn:ietf:params:jmap:mail"
    }
}
