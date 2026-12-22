package com.otusfoss.calendar.core.sync.data

import com.otusfoss.calendar.core.calendars.domain.AccountKey
import com.otusfoss.calendar.core.events.domain.EventKey
import com.otusfoss.calendar.core.storage.StoreSpec
import com.otusfoss.calendar.core.storage.TextCodec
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
    ) : ChangeAction

    @Serializable
    @SerialName("update")
    data class Update(
        val patch: JsonObject,
    ) : ChangeAction

    @Serializable
    @SerialName("destroy")
    data object Destroy : ChangeAction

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
) {
    val account: AccountKey get() = AccountKey(loginId, accountId)

    /** The key of the event this changes. */
    val eventKey: EventKey get() = EventKey(account, target)

    val ref: ObjectRef get() = ObjectRef(account, kind, target)
}

/** One object of one account; changes to it go out in the order they were made. */
internal data class ObjectRef(
    val account: AccountKey,
    val kind: ObjectKind,
    val target: String,
)

/**
 * The next change of [loginId] that may go: the first one of its object, not held, not [passed]
 * over in this run, and with nothing to wait for.
 */
internal fun List<WaitingChange>.nextFor(
    loginId: String,
    passed: Set<String>,
): WaitingChange? {
    val waiting = mapTo(HashSet()) { it.id }
    val busy = HashSet<ObjectRef>()
    return firstOrNull { change ->
        val first = busy.add(change.ref)
        first && change.loginId == loginId && !change.held && change.id !in passed && change.needs !in waiting
    }
}

/** The changes that wait, by login, written at once so they survive the app closing right after. */
internal object WaitingChangeStore : StoreSpec<String, List<WaitingChange>>(
    "calendar_changes",
    TextCodec.Text,
    TextCodec.json(ListSerializer(WaitingChange.serializer())),
    commit = true,
)

/**
 * The device id of each event made on this device, by login, then account, then server id, so its
 * key stays the same after the server names it, and after the cache is lost.
 */
internal object EventNameStore : StoreSpec<String, Map<String, Map<String, String>>>(
    "calendar_event_names",
    TextCodec.Text,
    TextCodec.json(MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))),
    commit = true,
)
