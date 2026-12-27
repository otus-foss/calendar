package com.otusfoss.calendar.core.sync.data

import com.otusfoss.core.jmap.ChangesMethod
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.JmapFilter
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapRequestBuilder
import com.otusfoss.core.jmap.JmapResponse
import com.otusfoss.core.jmap.JmapSession
import com.otusfoss.core.jmap.JmapSort
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.calendars.CalendarEvent
import com.otusfoss.core.jmap.calendars.ParseEventsMethod
import com.otusfoss.core.jmap.calendars.isCalendarFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** A mail as far as Calendar reads one: who sent it, where it is, and which files came with it. */
@Serializable
internal data class MailHead(
    val id: String,
    val receivedAt: String = "",
    val mailboxIds: Map<String, Boolean> = emptyMap(),
    val from: List<Sender>? = null,
    val attachments: List<Part>? = null,
) {
    /** The first calendar file; senders often add the same one a second time. */
    val calendarFile: String?
        get() =
            attachments
                .orEmpty()
                .firstOrNull { isCalendarFile(it.type.orEmpty()) && it.size <= LARGEST_FILE }
                ?.blobId

    /** The one address it is from; null when it names several or none. */
    val sender: String? get() = from?.singleOrNull()?.email

    @Serializable
    data class Sender(
        val email: String? = null,
    )

    @Serializable
    data class Part(
        val blobId: String? = null,
        val type: String? = null,
        val size: Long = 0,
    )
}

@Serializable
private data class MailboxHead(
    val id: String,
    val role: String? = null,
)

/**
 * Whether the mails of [accountId] can be read for invitations: they are the user's own, and the server
 * reads calendar files. A request is refused whole when the session lacks one of its capabilities.
 */
internal fun JmapSession.readsMail(accountId: String): Boolean =
    accountId == accountFor(JmapCapability.CALENDARS) &&
        capabilities.containsAll(MAIL_READING) &&
        accounts[accountId]?.capabilities.orEmpty().containsAll(MAIL_READING)

/** What happened to an account's mails up to [state]. */
internal class MailChanges(
    val state: String,
    val arrived: List<MailHead>,
    /** The mails that changed, such as by a move; null when it does not say, as in a first read. */
    val updated: Set<String>?,
    val gone: Set<String>,
    /** Whether there are no further changes. */
    val complete: Boolean,
)

/** Where the mails of an account are, by the [roles] of its mailboxes. */
internal class MailPlaces(
    private val roles: Map<String, String?>,
    private val mails: Map<String, Set<String>>,
) {
    /** The place of a mail that was asked for. */
    fun of(mailId: String): MailPlace = mails[mailId]?.let(::of) ?: MailPlace.Gone

    fun of(mailboxIds: Set<String>): MailPlace {
        val held = mailboxIds.map { roles[it] }
        return when {
            JUNK in held -> MailPlace.Junk
            TRASH in held -> MailPlace.Trash
            else -> MailPlace.Kept
        }
    }
}

/**
 * Asks for the mails that arrived or changed since the state [since]. Without one it asks for the
 * newest [FIRST_READ_MAILS] with a file that arrived in the [FIRST_READ] before [now]. The result
 * reads the answer.
 */
internal fun JmapRequestBuilder.mailChanges(
    accountId: String,
    since: String?,
    batch: Int,
    now: Instant,
): (JmapResponse) -> MailChanges =
    if (since ==
        null
    ) {
        recentMails(accountId, minOf(batch, FIRST_READ_MAILS), now)
    } else {
        changedMails(accountId, since, batch)
    }

private fun JmapRequestBuilder.changedMails(
    accountId: String,
    since: String,
    batch: Int,
): (JmapResponse) -> MailChanges {
    val changes = call(ChangesMethod(MailHeadType, accountId, since, batch))
    val created = call(mailHeads(accountId, JmapIds.Result(changes.resultOf("/created"))))
    return { response ->
        val result = response[changes]
        MailChanges(
            state = result.newState,
            arrived = response[created].list,
            updated = result.updated.toSet(),
            gone = result.destroyed.toSet(),
            complete = !result.hasMoreChanges,
        )
    }
}

private fun JmapRequestBuilder.recentMails(
    accountId: String,
    limit: Int,
    now: Instant,
): (JmapResponse) -> MailChanges {
    // Asked for first, so a mail that comes in between is new to the next sync.
    val state = call(mailHeads(accountId, JmapIds.Of(emptyList())))
    val query = call(recentMailIds(accountId, now, limit))
    val found = call(mailHeads(accountId, JmapIds.Result(query.resultOf("/ids"))))
    return { response ->
        val ids = response[query]
        // A server that gives fewer per call than a first read takes may hold further ones.
        val complete = ids.limit == null && (ids.ids.size < limit || limit == FIRST_READ_MAILS)
        MailChanges(response[state].state, response[found].list, updated = null, gone = emptySet(), complete)
    }
}

/** The ids of the newest mails with a file that arrived in the [FIRST_READ] before [now]. */
private fun recentMailIds(
    accountId: String,
    now: Instant,
    limit: Int,
    position: Int = 0,
): QueryMethod<MailHead> {
    val filter =
        buildJsonObject {
            put("after", JsonPrimitive(Instant.fromEpochSeconds((now - FIRST_READ).epochSeconds).toString()))
            put("hasAttachment", JsonPrimitive(true))
        }
    val newest = listOf(JmapSort("receivedAt", isAscending = false))
    val from = mapOf("position" to JsonPrimitive(position))
    return QueryMethod(MailHeadType, accountId, JmapFilter.Condition(filter), newest, limit, extra = from)
}

/** Only what tells an invitation, so no subject, preview or text of a mail is ever read. */
private fun mailHeads(
    accountId: String,
    ids: JmapIds,
) = GetMethod(
    MailHeadType,
    accountId,
    ids,
    listOf("id", "receivedAt", "mailboxIds", "from", "attachments"),
    mapOf("bodyProperties" to JsonArray(listOf("blobId", "type", "size").map(::JsonPrimitive))),
)

/** What changed in the mails [since], in a request of its own; the result reads the answer. */
internal suspend fun CalendarAccountCalls.mailSince(
    since: String,
    now: Instant,
): () -> MailChanges {
    lateinit var read: (JmapResponse) -> MailChanges
    val response = connection.send { read = mailChanges(accountId, since, getBatch, now) }
    return { read(response) }
}

/**
 * The first read of [mailChanges] in requests of its own, page by page, however few mails the server
 * gives in one call.
 */
internal suspend fun CalendarAccountCalls.recentMails(now: Instant): MailChanges {
    val state = connection.call(mailHeads(accountId, JmapIds.Of(emptyList()))).state
    val ids = LinkedHashSet<String>()
    do {
        val page = connection.call(recentMailIds(accountId, now, FIRST_READ_MAILS - ids.size, ids.size)).ids
    } while (ids.addAll(page) && ids.size < FIRST_READ_MAILS)
    val heads =
        ids
            .take(FIRST_READ_MAILS)
            .chunked(getBatch)
            .flatMap { connection.call(mailHeads(accountId, JmapIds.Of(it))).list }
    return MailChanges(state, heads, updated = null, gone = emptySet(), complete = true)
}

/** What each mailbox is for, and where the mails [ids] are now. */
internal suspend fun CalendarAccountCalls.mailPlaces(ids: Collection<String>): MailPlaces {
    lateinit var boxes: JmapCall<GetResult<MailboxHead>>
    lateinit var mails: List<JmapCall<GetResult<MailHead>>>
    val response =
        connection.send {
            boxes = call(GetMethod(MailboxHeadType, accountId, properties = listOf("id", "role")))
            mails =
                ids.chunked(getBatch).map {
                    call(GetMethod(MailHeadType, accountId, JmapIds.Of(it), listOf("id", "mailboxIds")))
                }
        }
    return MailPlaces(
        roles = response[boxes].list.associate { it.id to it.role },
        mails = mails.flatMap { response[it].list }.associate { it.id to it.mailboxIds.keys },
    )
}

/** The events in each of the calendar files [blobIds]; none for a file the server cannot read. */
internal suspend fun CalendarAccountCalls.eventsInFiles(blobIds: List<String>): Map<String, List<CalendarEvent>> =
    blobIds.distinct().chunked(callBatch).fold(emptyMap()) { read, some ->
        lateinit var calls: Map<String, JmapCall<List<CalendarEvent>>>
        val response = connection.send { calls = some.associateWith { call(ParseEventsMethod(accountId, it)) } }
        read + calls.mapValues { (_, call) -> response.eventsOf(call) }
    }

private fun JmapResponse.eventsOf(file: JmapCall<List<CalendarEvent>>): List<CalendarEvent> =
    try {
        this[file]
    } catch (error: JmapException.MethodError) {
        // One file the server fails on must not hold up the others at every sync.
        if (error.type == "serverUnavailable") throw error
        emptyList()
    }

private val MailHeadType = JmapType("Email", JmapCapability.MAIL, MailHead.serializer())
private val MailboxHeadType = JmapType("Mailbox", JmapCapability.MAIL, MailboxHead.serializer())

private val MAIL_READING = setOf(JmapCapability.MAIL, JmapCapability.CALENDARS_PARSE)

private const val JUNK = "junk"
private const val TRASH = "trash"

/** How far back the first read goes, and how many mails it looks at. */
private val FIRST_READ = 90.days
private const val FIRST_READ_MAILS = 250

/** An invitation is a few kilobytes, so a larger file is left to Mail. */
private const val LARGEST_FILE = 256 * 1024
