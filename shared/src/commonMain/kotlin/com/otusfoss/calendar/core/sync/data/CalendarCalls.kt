package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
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
import com.otusfoss.core.jmap.calendars.SendSchedulingMessages
import com.otusfoss.core.jmap.calendars.bareAddress
import com.otusfoss.core.jmap.calendars.onSuccessSetIsDefault
import com.otusfoss.core.jmap.login.JmapLogin
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.Instant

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

/** The calls for [account]; null when its login is gone or no longer reaches it. */
internal suspend fun JmapConnections.callsFor(account: AccountKey): CalendarAccountCalls? {
    val login = savedLogins().firstOrNull { it.id == account.loginId } ?: return null
    val calendars = calendarsOf(login)
    return calendars.takeIf { there -> there.accounts.any { it.id == account.accountId } }?.account(account.accountId)
}

/** What an account says about itself. A part that failed throws when it is read. */
internal class AccountAnswer(
    private val calendarList: () -> List<JsonObject>,
    private val identityList: () -> List<ParticipantIdentity>,
    private val changePage: (() -> EventChangesPage)?,
    /** The first page of what changed in the mails; null for an account whose mails are not read. */
    val mailPage: (() -> MailChanges)?,
) {
    fun calendars(): List<JsonObject> = calendarList()

    /** Who the account takes part in events as, the default first. Each has an address. */
    fun identities(): List<ParticipantIdentity> = identityList()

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
    val connection: JmapConnection,
    private val session: JmapSession,
    val accountId: String,
) {
    val getBatch: Int get() = session.getBatch
    val setBatch: Int get() = session.setBatch
    val callBatch: Int get() = session.callBatch
    val readsMail: Boolean get() = session.readsMail(accountId)

    /**
     * Calendars, addresses and, from [eventState], the changes to events, in one request. With them
     * come the changes to mails since [mailState], or without one the recent mails before [now].
     */
    suspend fun read(
        eventState: String?,
        mailState: String?,
        now: Instant,
    ): AccountAnswer {
        lateinit var calendars: JmapCall<GetResult<JsonObject>>
        lateinit var identities: JmapCall<GetResult<ParticipantIdentity>>
        var changes: ChangeCalls? = null
        var mails: ((JmapResponse) -> MailChanges)? = null
        val response =
            connection.send {
                calendars = call(GetMethod(RawCalendarType, accountId))
                identities = call(GetMethod(ParticipantIdentityType, accountId))
                changes = eventState?.let { changeCalls(it) }
                if (readsMail) mails = mailChanges(accountId, mailState, getBatch, now)
            }
        return AccountAnswer(
            calendarList = { response[calendars].list },
            identityList = {
                response[identities]
                    .list
                    .filter { it.calendarAddress.bareAddress().isNotEmpty() }
                    .sortedByDescending { it.isDefault }
            },
            changePage = changes?.let { calls -> { calls.page(response) } },
            mailPage = mails?.let { read -> { read(response) } },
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
     * to change shows whether the server takes requests. With [ifInState], it does nothing once the
     * account's events have another state.
     */
    suspend fun setEvents(
        create: JsonObject? = null,
        update: Map<String, JsonObject> = emptyMap(),
        destroy: String? = null,
        notify: Boolean = false,
        ifInState: String? = null,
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
                        ifInState = ifInState,
                        extra = if (notify) SendSchedulingMessages else emptyMap(),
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
                            extra = makeDefault?.let(::onSuccessSetIsDefault).orEmpty(),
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

/** The creation id of the one object a set call creates. */
internal const val CREATION = "new"

/** Ids asked for in one query; the server answers with fewer when its own limit is lower. */
private const val QUERY_PAGE = 5000
