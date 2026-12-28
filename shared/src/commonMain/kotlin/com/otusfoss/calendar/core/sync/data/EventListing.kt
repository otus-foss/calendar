package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import kotlinx.datetime.LocalDateRange
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** One page of every event id. */
internal class EventIdPage(
    val ids: List<String>,
    val queryState: String,
    /** The data state when the first page was asked for; empty for a later page. */
    val state: String = "",
    /** The events that happen in the days asked for; null when the server did not name them all. */
    val near: Set<String>? = null,
)

/** The first page of event ids, with the state before it was read and which of all events are [near]. */
internal suspend fun CalendarAccountCalls.firstEventIds(near: LocalDateRange? = null): EventIdPage {
    lateinit var state: JmapCall<GetResult<CalendarEvent>>
    lateinit var query: JmapCall<QueryResult>
    var soon: JmapCall<QueryResult>? = null
    val response =
        connection.send {
            state = call(GetMethod(CalendarEventType, accountId, JmapIds.Of(emptyList())))
            soon = near?.let { call(eventsIn(it)) }
            query = call(idsFrom(position = 0))
        }
    val result = response[query]
    return EventIdPage(result.ids, result.queryState, response[state].state, soon?.let { response.allOrNull(it) })
}

/** A further page of event ids, from [position]. */
private suspend fun CalendarAccountCalls.eventIds(position: Long): EventIdPage {
    val result = connection.call(idsFrom(position))
    return EventIdPage(result.ids, result.queryState)
}

private fun CalendarAccountCalls.idsFrom(position: Long) =
    QueryMethod(
        CalendarEventType,
        accountId,
        limit = QUERY_PAGE,
        extra = mapOf("position" to JsonPrimitive(position)),
    )

/** The events and series that happen in [days], which the server counts in UTC. */
private fun CalendarAccountCalls.eventsIn(days: LocalDateRange) =
    QueryMethod(
        CalendarEventType,
        accountId,
        JmapFilter.Condition(
            buildJsonObject {
                put("after", JsonPrimitive("${days.start}T00:00:00"))
                put("before", JsonPrimitive("${days.endInclusive}T00:00:00"))
            },
        ),
        limit = QUERY_PAGE,
        extra = mapOf("calculateTotal" to JsonPrimitive(true)),
    )

/** Every id [query] found; null when it failed, or one page did not hold them all. */
private fun JmapResponse.allOrNull(query: JmapCall<QueryResult>): Set<String>? =
    try {
        val result = this[query]
        result.ids.toSet().takeIf { ids -> (result.total ?: 0) <= ids.size }
    } catch (expected: JmapException.MethodError) {
        null
    }

/** Every event id an account has, and the data [state] when the first page was asked for. */
internal class EventIds(
    val ids: Set<String>,
    val state: String,
    /** Whether nothing changed between the pages, so an id that is not here is not at the server. */
    val stable: Boolean,
)

/** Every event id: those of [first] and of the pages after it, until a page is empty. */
internal suspend fun CalendarAccountCalls.allIds(first: EventIdPage): EventIds {
    val ids = LinkedHashSet(first.ids)
    var page = first
    var position = 0L
    var pages = 1
    while (page.ids.isNotEmpty()) {
        if (++pages > MAX_PAGES || ids.size > MAX_EVENT_IDS) {
            throw JmapException.MethodError("serverFail", "The list of events does not end")
        }
        position += page.ids.size
        page = eventIds(position)
        // Events that changed between pages may have moved past the position asked for.
        val moved = page.queryState != first.queryState
        // A page with nothing new means the server does not page, so ids may be missing.
        val stuck = !ids.addAll(page.ids) && page.ids.isNotEmpty()
        if (moved || stuck) return EventIds(ids, first.state, stable = false)
    }
    return EventIds(ids, first.state, stable = true)
}

/** The events [ids], asked for in halves while one answer would be too large. */
internal suspend fun CalendarAccountCalls.eventsInParts(ids: List<String>): List<CalendarEvent> =
    try {
        events(ids)
    } catch (error: JmapException.ResponseTooLarge) {
        if (ids.size == 1) throw error
        ids.chunked((ids.size + 1) / 2).flatMap { eventsInParts(it) }
    }

/** How often a reading of every event starts over when events change while it pages. */
internal const val FULL_READ_TRIES = 3

/** The most pages of changes or ids, and the most ids, so that a server cannot keep a sync running. */
internal const val MAX_PAGES = 1_000
private const val MAX_EVENT_IDS = 100_000

/** Ids asked for in one query; the server answers with fewer when its own limit is lower. */
private const val QUERY_PAGE = 5000
