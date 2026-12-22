package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.ChangesResult
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnection
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.JmapSession
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.QueryResult
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.SetResult
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.CalendarEventType
import com.otusfoss.core.jmap.calendars.CalendarsCapability
import com.otusfoss.core.jmap.calendars.ParticipantIdentity
import com.otusfoss.core.jmap.calendars.ParticipantIdentityType
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject

// The JMAP calls of this package that Core's `jmap-calendars` and `JmapConnections` will offer.
// Everything that talks about calendars goes through here, so it can be replaced in one place.

/** The `Calendar` type as raw JSON: the cache keeps the whole object. */
private val RawCalendarType = JmapType("Calendar", JmapCapability.CALENDARS, JsonObject.serializer())

/** One login's connection with the session it answered. */
internal class LoginCalendars(
    private val connection: JmapConnection,
    private val session: JmapSession,
) {
    /** The accounts that hold calendars, without their addresses. */
    val accounts: List<StoredAccount>
        get() {
            val own = session.accountFor(JmapCapability.CALENDARS)
            return session.accounts
                .filterValues { JmapCapability.CALENDARS in it.capabilities }
                .map { (id, account) ->
                    StoredAccount(id, account.name, id == own, account.isReadOnly, session.mayCreateCalendar(id))
                }
        }

    fun account(accountId: String) = CalendarAccountCalls(connection, session, accountId)
}

private fun JmapSession.mayCreateCalendar(accountId: String): Boolean =
    accountCapability(accountId, JmapCapability.CALENDARS, CalendarsCapability.serializer())?.mayCreateCalendar == true

internal suspend fun JmapConnections.calendarsOf(login: JmapLogin): LoginCalendars {
    val connection = connection(login)
    return LoginCalendars(connection, connection.session())
}

/** What an account says about itself. A part that failed throws when it is read. */
internal class AccountAnswer(
    private val calendarList: () -> List<JsonObject>,
    private val addressList: () -> List<String>,
    private val changePage: (() -> EventChangesPage)?,
) {
    fun calendars(): List<JsonObject> = calendarList()

    /** The addresses the account takes part in events as, the default first. */
    fun addresses(): List<String> = addressList()

    /** The first page of changes; null when no state was passed. */
    fun changes(): EventChangesPage? = changePage?.invoke()
}

/** What changed since one state. [changed] is whole events, [gone] the ids that are no longer there. */
internal class EventChangesPage(
    val oldState: String,
    val newState: String,
    val hasMore: Boolean,
    val changed: List<CalendarEvent>,
    val gone: List<String>,
)

/** One page of every event id, with the data state when it was asked for. */
internal class EventIdPage(
    val ids: List<String>,
    val queryState: String,
    val state: String?,
)

/** The calls for one account. */
internal class CalendarAccountCalls(
    private val connection: JmapConnection,
    private val session: JmapSession,
    val accountId: String,
) {
    val getBatch: Int get() = session.getBatch

    /** Calendars, addresses and, from [eventState], the changes to events, in one request. */
    suspend fun read(eventState: String?): AccountAnswer {
        lateinit var calendars: JmapCall<GetResult<JsonObject>>
        lateinit var identities: JmapCall<GetResult<ParticipantIdentity>>
        var changes: ChangeCalls? = null
        val response =
            connection.send {
                calendars = call(GetMethod(RawCalendarType, accountId))
                identities = call(GetMethod(ParticipantIdentityType, accountId))
                changes = eventState?.let { changeCalls(it) }
            }
        return AccountAnswer(
            calendarList = { response[calendars].list },
            addressList = {
                response[identities]
                    .list
                    .sortedByDescending { it.isDefault }
                    .map { it.calendarAddress.bareAddress() }
                    .filter { it.isNotEmpty() }
                    .distinct()
            },
            changePage = changes?.let { calls -> { calls.page(response) } },
        )
    }

    /** A further page of changes from [state]. */
    suspend fun changes(state: String): EventChangesPage {
        lateinit var calls: ChangeCalls
        val response = connection.send { calls = changeCalls(state) }
        return calls.page(response)
    }

    /** Every calendar of the account. */
    suspend fun calendars(): List<JsonObject> = connection.call(GetMethod(RawCalendarType, accountId)).list

    /** Event ids from [position]; [withState] also asks for the state the ids are read at. */
    suspend fun eventIds(
        position: Long,
        withState: Boolean,
    ): EventIdPage {
        lateinit var query: JmapCall<QueryResult>
        var state: JmapCall<GetResult<CalendarEvent>>? = null
        val response =
            connection.send {
                if (withState) state = call(GetMethod(CalendarEventType, accountId, JmapIds.Of(emptyList())))
                val from = mapOf("position" to JsonPrimitive(position))
                query = call(QueryMethod(CalendarEventType, accountId, limit = QUERY_PAGE, extra = from))
            }
        val result = response[query]
        return EventIdPage(
            ids = result.ids,
            queryState = result.queryState,
            state = state?.let { response[it].state },
        )
    }

    /** The events [ids] that the account still has; at most [getBatch] at once. */
    suspend fun events(ids: List<String>): List<CalendarEvent> =
        connection.call(GetMethod(CalendarEventType, accountId, JmapIds.Of(ids))).list

    suspend fun eventsWithUid(uid: String): List<CalendarEvent> {
        val filter = JmapFilter.Condition(buildJsonObject { put("uid", JsonPrimitive(uid)) })
        return connection
            .request {
                val query = call(QueryMethod(CalendarEventType, accountId, filter))
                call(GetMethod(CalendarEventType, accountId, JmapIds.Result(query.resultOf("/ids"))))
            }.list
    }

    /**
     * One `CalendarEvent/set`, and the events of [update] as they are after it. A call with nothing
     * to change shows whether the server takes requests.
     */
    suspend fun setEvents(
        create: JsonObject? = null,
        update: Map<String, JsonObject> = emptyMap(),
        destroy: String? = null,
        notify: Boolean = false,
    ): Pair<SetResult, () -> List<CalendarEvent>> {
        lateinit var set: JmapCall<SetResult>
        lateinit var get: JmapCall<GetResult<CalendarEvent>>
        val response =
            connection.send {
                val method =
                    SetMethod(
                        CalendarEventType,
                        accountId,
                        create = create?.let { mapOf(CREATION to it) }.orEmpty(),
                        update = update,
                        destroy = listOfNotNull(destroy),
                        extra = scheduling(notify),
                    )
                set = call(method)
                get = call(GetMethod(CalendarEventType, accountId, JmapIds.Of(update.keys.toList())))
            }
        return response[set] to { response[get].list }
    }

    /**
     * One `Calendar/set`, and every calendar as it is after it. [makeDefault] is a calendar id that
     * becomes the account's default.
     */
    suspend fun setCalendars(
        create: JsonObject? = null,
        update: Map<String, JsonObject> = emptyMap(),
        makeDefault: String? = null,
    ): Pair<SetResult, () -> List<JsonObject>> {
        lateinit var set: JmapCall<SetResult>
        lateinit var get: JmapCall<GetResult<JsonObject>>
        val response =
            connection.send {
                set =
                    call(
                        SetMethod(
                            RawCalendarType,
                            accountId,
                            create = create?.let { mapOf(CREATION to it) }.orEmpty(),
                            update = update,
                            extra = makeDefault?.let { mapOf("onSuccessSetIsDefault" to JsonPrimitive(it)) }.orEmpty(),
                        ),
                    )
                get = call(GetMethod(RawCalendarType, accountId))
            }
        return response[set] to { response[get].list }
    }

    private fun JmapRequestBuilder.changeCalls(state: String): ChangeCalls {
        val changes = call(ChangesMethod(CalendarEventType, accountId, state, session.getBatch))
        val created = changes.resultOf("/created")
        val updated = changes.resultOf("/updated")
        return ChangeCalls(
            changes,
            call(GetMethod(CalendarEventType, accountId, JmapIds.Result(created))),
            call(GetMethod(CalendarEventType, accountId, JmapIds.Result(updated))),
        )
    }
}

private class ChangeCalls(
    val changes: JmapCall<ChangesResult>,
    val created: JmapCall<GetResult<CalendarEvent>>,
    val updated: JmapCall<GetResult<CalendarEvent>>,
) {
    fun page(response: JmapResponse): EventChangesPage {
        val result = response[changes]
        val made = response[created]
        val changed = response[updated]
        if (result.newState.isEmpty()) throw JmapException.NotJmap("changes without a state")
        return EventChangesPage(
            oldState = result.oldState,
            newState = result.newState,
            hasMore = result.hasMoreChanges,
            changed = made.list + changed.list,
            gone = result.destroyed + made.notFound + changed.notFound,
        )
    }
}

/** Whether the user may read the calendar's events. */
internal fun JsonObject.mayRead(): Boolean = right("mayReadItems")

/** Whether the calendar allows the user to answer its invitations. Core's rights do not read it yet. */
internal fun JsonObject.mayAnswer(): Boolean = right("mayRSVP")

/** Whether the user may delete the calendar. */
internal fun JsonObject.mayDelete(): Boolean = right("mayDelete")

private fun JsonObject.right(name: String): Boolean =
    ((this["myRights"] as? JsonObject)?.get(name) as? JsonPrimitive)?.booleanOrNull == true

private fun scheduling(notify: Boolean) =
    if (notify) mapOf("sendSchedulingMessages" to JsonPrimitive(true)) else emptyMap()

/** The creation id of the one object a set call creates. */
internal const val CREATION = "new"

/** Ids asked for in one query; the server answers with fewer when its own limit is lower. */
private const val QUERY_PAGE = 5000
