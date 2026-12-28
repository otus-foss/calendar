package com.otusfoss.calendar

import com.otusfoss.core.jmap.JmapCapability
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.util.Base64

internal const val PASSWORD = "secret"

/** A host the server cannot be reached on. */
internal const val UNKNOWN_HOST = "nowhere.test"

/**
 * A JMAP server shaped like Stalwart that takes [PASSWORD] for any user. The account is named
 * after the user's domain, so alex@studio.test reads Studio. [offersCalendars] says whether the
 * account has calendars or only mail.
 */
internal fun fakeCalendarServer(
    offersCalendars: Boolean = true,
    before: suspend () -> Unit = {},
) = MockEngine { request ->
    before()
    if (request.url.host == UNKNOWN_HOST) throw IOException("Unknown host")
    val user = request.headers[HttpHeaders.Authorization]?.let(::signedInUser)
    val json = headersOf(HttpHeaders.ContentType, "application/json")
    when {
        user == null -> respond("", HttpStatusCode.Unauthorized)
        request.method == HttpMethod.Get -> respond(session(user, offersCalendars), HttpStatusCode.OK, json)
        else -> respond(emptyResults((request.body as TextContent).text), HttpStatusCode.OK, json)
    }
}

/** The user of a Basic [authorization] that has the right password, else null. */
private fun signedInUser(authorization: String): String? =
    String(Base64.getDecoder().decode(authorization.removePrefix("Basic ")))
        .takeIf { it.endsWith(":$PASSWORD") }
        ?.removeSuffix(":$PASSWORD")

private fun session(
    user: String,
    offersCalendars: Boolean,
): String {
    val service = if (offersCalendars) JmapCapability.CALENDARS else JmapCapability.MAIL
    val account = user.substringAfter('@').substringBefore('.').replaceFirstChar { it.uppercase() }
    return """{"capabilities": {"urn:ietf:params:jmap:core": {}, "$service": {}},
        "accounts": {"c1": {"name": "$account", "accountCapabilities": {"$service": {}}}},
        "primaryAccounts": {"$service": "c1"}, "username": "$user", "apiUrl": "/jmap/"}"""
}

/** Answers every call in [body] with an empty list, which is all a sign-in asks for. */
private fun emptyResults(body: String): String =
    Json
        .parseToJsonElement(body)
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
        .joinToString(",", prefix = """{"methodResponses": [""", postfix = "]}") { call ->
            val (name, arguments, id) = call.jsonArray
            val account = arguments.jsonObject.getValue("accountId")
            """[$name, {"accountId": $account, "state": "0", "list": [], "notFound": []}, $id]"""
        }
