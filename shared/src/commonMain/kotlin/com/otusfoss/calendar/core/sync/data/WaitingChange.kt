package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.storage.StoreSpec
import com.otusfoss.calendar.core.storage.TextCodec
import com.otusfoss.calendar.core.sync.domain.RefusedChange
import com.otusfoss.core.jmap.calendars.ParticipationStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlin.uuid.Uuid

/** An id for an object the server has not named. A JMAP id holds no colon, so none looks like it. */
internal fun deviceId(): String = "device:${Uuid.random()}"

/** What a waiting change is about. */
@Serializable
internal enum class ObjectKind { Event, Calendar }

/** What a waiting change does. Only [Create] carries a whole object; the others say what differs. */
@Serializable
internal sealed interface ChangeAction {
    @Serializable
    @SerialName("create")
    data class Create(
        val properties: JsonObject,
        /** The calendars the account had when this first went out, which a new one is not among. */
        val knownIds: Set<String> = emptySet(),
        /** The series this is the later part of; null for any other event. */
        val split: SplitSource? = null,
        /** The event of another account this is the copy of, when it moved here; null for any other. */
        val moved: MoveSource? = null,
        /** The user's answer, when this is an invitation that was only in a mail; null for any other event. */
        val answer: ParticipationStatus? = null,
    ) : ChangeAction

    @Serializable
    @SerialName("update")
    data class Update(
        val patch: JsonObject,
        /**
         * What the dates of the series changed when this was made, to see what others did to them
         * since. Null when it does not concern them.
         */
        val datesBefore: JsonObject? = null,
        /** The first occurrence it takes out, when it ends a series. */
        val endsBefore: String? = null,
        /** The address of each participant the patch writes into, by their key, as it was then. */
        val people: Map<String, String> = emptyMap(),
    ) : ChangeAction

    @Serializable
    @SerialName("destroy")
    data class Destroy(
        /** Whether the user deleted one event, so that a series made of it since stays. */
        val single: Boolean = false,
        /** For a move, the event as the copy was made from it; one that reads differently stays. */
        val copied: JsonObject? = null,
    ) : ChangeAction

    /** Makes a calendar its account's default. */
    @Serializable
    @SerialName("default")
    data object MakeDefault : ChangeAction
}

/** One change that shows on the device and waits for the server. */
@Serializable
internal data class WaitingChange(
    val id: String,
    val loginId: String,
    val accountId: String,
    val kind: ObjectKind,
    /** The object's id on this device: a device id for one the server has not named. */
    val target: String,
    val action: ChangeAction,
    /** A change that must reach the server first, such as the create before a move's delete. */
    val needs: String? = null,
    /** Kept back until it is sent by hand or the app starts again, so the user can undo it. */
    val held: Boolean = false,
    /** Whether the server tells the event's people (`sendSchedulingMessages`). */
    val notify: Boolean = false,
    /** Whether a request with it went out, so only the answer may be missing. */
    val sent: Boolean = false,
    /** What to queue if this is refused: the deletes of the events the same save made before it. */
    val onRefusal: List<WaitingChange> = emptyList(),
    /** The form that made this, as text to offer again if it is refused; empty when none did. */
    val form: List<String> = emptyList(),
    /** Its place in the whole queue when it was saved, since the store keeps the queue by login. */
    val position: Int = 0,
) {
    val account: AccountKey get() = AccountKey(loginId, accountId)

    /** Whether it answers an invitation that was only in a mail. */
    val answersMail: Boolean get() = (action as? ChangeAction.Create)?.answer != null

    /** The key of the event this changes. */
    val eventKey: EventKey get() = EventKey(account, target)

    val ref: ObjectRef get() = ObjectRef(account, kind, target)

    /**
     * The objects whose earlier changes go first: its own, the one it is made from, and for a pick of
     * the default calendar the account's earlier picks, so that the last one stands.
     */
    val follows: List<ObjectRef> get() {
        val create = action as? ChangeAction.Create
        // No object has an empty id.
        val default = ObjectRef(account, ObjectKind.Calendar, "").takeIf { action == ChangeAction.MakeDefault }
        return listOfNotNull(ref, default, create?.split?.ref, create?.moved?.ref)
    }
}

/** One object of one account; changes to it go out in the order they were made. */
internal data class ObjectRef(
    val account: AccountKey,
    val kind: ObjectKind,
    val target: String,
)

/**
 * The next change of [loginId] that may go: the first one of what it [follows][WaitingChange.follows],
 * not held, not [passed] over in this run, and with nothing to wait for.
 */
internal fun List<WaitingChange>.nextFor(
    loginId: String,
    passed: Set<String>,
): WaitingChange? {
    val waiting = mapTo(HashSet()) { it.id }
    val busy = HashSet<ObjectRef>()
    return firstOrNull { change ->
        val first = change.follows.count(busy::add) == change.follows.size
        first && change.loginId == loginId && !change.held && change.id !in passed && change.needs !in waiting
    }
}

/**
 * [create] and what followed it up to the destroy that takes it back, when that destroy may go: none
 * of them is held, so nothing can be undone any more, and none waits for a change of another object.
 * Null when the server has to hear of them.
 */
internal fun List<WaitingChange>.takenBack(create: WaitingChange): Set<String>? {
    val same = filter { it.ref == create.ref }
    val end = same.indexOfFirst { it.action is ChangeAction.Destroy }
    // An organizer waits to hear the answer, also of a user who deletes the event right after.
    if (end < 0 || create.answersMail) return null
    val chain = same.take(end + 1)
    val ids = chain.mapTo(HashSet()) { it.id }
    val others = mapTo(HashSet()) { it.id } - ids
    return ids.takeIf { chain.none { it.held || it.needs in others } }
}

/** The changes that wait, by login, written at once so they survive the app closing right after. */
internal object WaitingChangeStore : StoreSpec<String, List<WaitingChange>>(
    "changes",
    TextCodec.Text,
    TextCodec.json(ListSerializer(WaitingChange.serializer())),
    commit = true,
)

/**
 * The device id of each event made on this device, by login, then account, then server id, so its
 * key stays the same after the server names it, and after the cache is lost.
 */
internal object EventNameStore : StoreSpec<String, Map<String, Map<String, String>>>(
    "event_names",
    TextCodec.Text,
    TextCodec.json(MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))),
    commit = true,
)

/** The refusals the user was not told yet, by the refused change's id. */
internal object UnheardStore : StoreSpec<String, RefusedChange>(
    "refusals",
    TextCodec.Text,
    TextCodec({ it.name }, { name -> RefusedChange.entries.firstOrNull { it.name == name } }),
    commit = true,
)
